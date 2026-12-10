package com.peanutbutter.jelly.practice

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.os.Build
import android.os.Process
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.peanutbutter.jelly.chartkit.ArrangementSectionRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tanh

/**
 * Isolated observable stereo VU meter (Compose snapshot state) so 60 fps updates
 * only invalidate the meter Canvas itself.
 */
class PracticeStereoMeter {
    var left by mutableFloatStateOf(0f)
        private set
    var right by mutableFloatStateOf(0f)
        private set

    fun update(targetLeft: Float, targetRight: Float, dt: Float) {
        val clampedDt = dt.coerceIn(0.001f, 0.1f)
        val maxRise = 20.0f * clampedDt
        val maxFall = 3.2f * clampedDt
        val tl = targetLeft.coerceIn(0f, 1f)
        val tr = targetRight.coerceIn(0f, 1f)
        left = if (tl >= left) min(tl, left + maxRise) else max(tl, left - maxFall)
        right = if (tr >= right) min(tr, right + maxRise) else max(tr, right - maxFall)
        if (left < 0.002f && tl == 0f) left = 0f
        if (right < 0.002f && tr == 0f) right = 0f
    }

    fun reset() {
        left = 0f
        right = 0f
    }
}

/**
 * Isolated playhead clock so 30 Hz scrub-bar updates don't recompose the whole transport bar or chart.
 */
class PracticePlayheadClock {
    var currentTime by mutableDoubleStateOf(0.0)
}

/**
 * Direct RAM-streaming AAC stem buffer using MediaExtractor + MediaCodec.
 * Uses separate ringLock (nanosecond audio-thread reads) and codecLock (worker decodes),
 * plus presentationTimeUs sample-accurate trimming so all stems stay locked to the master songFrame.
 */
private class StreamingAacStemBuffer(
    private val file: File,
    private val targetSampleRate: Int,
    capacitySeconds: Double = 6.0,
) {
    private val capacity: Int = max(8192, (targetSampleRate * capacitySeconds).toInt())
    private val ringL = FloatArray(capacity)
    private val ringR = FloatArray(capacity)
    private var readIndex = 0
    private var writeIndex = 0
    private var availableFrames = 0
    private var bufferStartFrame = 0L
    private var decoderNextFrame = 0L
    private var isEOF = false

    private var loopHeadStartFrame = -1L
    private var loopHeadCount = 0
    private var loopHeadL = FloatArray(0)
    private var loopHeadR = FloatArray(0)

    private val ringLock = Any()
    private val codecLock = Any()
    val isRefilling = AtomicBoolean(false)

    private var extractor: MediaExtractor? = null
    private var codec: MediaCodec? = null
    private var sourceSampleRate = targetSampleRate
    private var sourceChannels = 2
    private var sourcePcmEncoding = AudioFormat.ENCODING_PCM_16BIT
    private var inputEOS = false
    private var outputEOS = false
    private var pendingSkipFrames = 0L
    private var syncPtsPending = false
    private var resamplePhase = 0.0

    init {
        openDecoder()
    }

    private fun openDecoder() {
        synchronized(codecLock) {
            closeDecoderLocked()
            val ext = MediaExtractor()
            try {
                ext.setDataSource(file.absolutePath)
                var trackIdx = -1
                var fmt: MediaFormat? = null
                for (i in 0 until ext.trackCount) {
                    val f = ext.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/")) {
                        trackIdx = i
                        fmt = f
                        break
                    }
                }
                if (trackIdx < 0 || fmt == null) {
                    ext.release()
                    synchronized(ringLock) { isEOF = true }
                    return
                }
                ext.selectTrack(trackIdx)
                sourceSampleRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else targetSampleRate
                sourceChannels = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
                val mime = fmt.getString(MediaFormat.KEY_MIME)!!
                val dec = MediaCodec.createDecoderByType(mime)
                dec.configure(fmt, null, null, 0)
                dec.start()
                extractor = ext
                codec = dec
                inputEOS = false
                outputEOS = false
            } catch (t: Throwable) {
                Log.w("PracticeAudioEngine", "Failed opening ${file.name}: ${t.message}")
                runCatching { ext.release() }
                synchronized(ringLock) { isEOF = true }
            }
        }
    }

    private fun closeDecoderLocked() {
        runCatching { codec?.stop() }
        runCatching { codec?.release() }
        runCatching { extractor?.release() }
        codec = null
        extractor = null
    }

    fun release() {
        synchronized(ringLock) {
            isEOF = true
            availableFrames = 0
            loopHeadStartFrame = -1L
            loopHeadCount = 0
            loopHeadL = FloatArray(0)
            loopHeadR = FloatArray(0)
        }
        synchronized(codecLock) {
            closeDecoderLocked()
        }
    }

    fun clearLoopHead() {
        synchronized(ringLock) {
            loopHeadStartFrame = -1L
            loopHeadCount = 0
            loopHeadL = FloatArray(0)
            loopHeadR = FloatArray(0)
        }
    }

    fun hasLoopHead(startFrame: Long): Boolean = synchronized(ringLock) {
        loopHeadStartFrame == startFrame && loopHeadCount > 0
    }

    fun needsRefill(currentSongFrame: Long, lowWaterFrames: Int): Boolean = synchronized(ringLock) {
        if (isEOF) return@synchronized false
        if (currentSongFrame > decoderNextFrame) return@synchronized true
        availableFrames < lowWaterFrames
    }

    fun seekAndPrefill(toTargetFrame: Long, prefillFrames: Int) {
        val clampedFrame = max(0L, toTargetFrame)
        val targetUs = (clampedFrame * 1_000_000L) / targetSampleRate.toLong()

        synchronized(codecLock) {
            val ext = extractor
            val dec = codec
            if (ext == null || dec == null) {
                synchronized(ringLock) {
                    readIndex = 0
                    writeIndex = 0
                    availableFrames = 0
                    bufferStartFrame = clampedFrame
                    decoderNextFrame = clampedFrame
                    isEOF = true
                }
                return
            }

            runCatching { dec.flush() }
            ext.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            inputEOS = false
            outputEOS = false
            pendingSkipFrames = 0L
            syncPtsPending = true
            resamplePhase = 0.0

            synchronized(ringLock) {
                readIndex = 0
                writeIndex = 0
                availableFrames = 0
                bufferStartFrame = clampedFrame
                decoderNextFrame = clampedFrame
                isEOF = false
            }

            refillLocked(upToFrames = min(capacity - 8192, prefillFrames), targetStartFrame = clampedFrame)
        }
    }

    fun refillIfNeeded(currentSongFrame: Long, lowWaterFrames: Int, targetFillFrames: Int) {
        val (currentAvail, eof, decNext) = synchronized(ringLock) {
            Triple(availableFrames, isEOF, decoderNextFrame)
        }
        if (eof) return
        val behind = currentSongFrame - decNext
        if (behind >= (targetSampleRate / 2).toLong()) {
            if (!isRefilling.compareAndSet(false, true)) return
            try {
                seekAndPrefill(currentSongFrame, targetFillFrames)
            } finally {
                isRefilling.set(false)
            }
            return
        }
        if (behind > 0L) {
            if (!isRefilling.compareAndSet(false, true)) return
            try {
                synchronized(codecLock) {
                    synchronized(ringLock) {
                        readIndex = writeIndex
                        availableFrames = 0
                        bufferStartFrame = currentSongFrame
                        decoderNextFrame = currentSongFrame
                    }
                    pendingSkipFrames += behind
                    refillLocked(upToFrames = min(capacity - 8192, targetFillFrames), targetStartFrame = currentSongFrame)
                }
            } finally {
                isRefilling.set(false)
            }
            return
        }
        if (currentAvail >= lowWaterFrames) return
        if (!isRefilling.compareAndSet(false, true)) return
        try {
            synchronized(codecLock) {
                refillLocked(upToFrames = min(capacity - 8192, targetFillFrames), targetStartFrame = 0L)
            }
        } finally {
            isRefilling.set(false)
        }
    }

    private fun refillLocked(upToFrames: Int, targetStartFrame: Long) {
        val ext = extractor ?: return
        val dec = codec ?: return
        val info = MediaCodec.BufferInfo()
        var eosTryAgainCount = 0
        var stalledCount = 0

        while (!outputEOS) {
            val (space, currentAvail, eof) = synchronized(ringLock) {
                Triple(capacity - availableFrames, availableFrames, isEOF)
            }
            if (eof || currentAvail >= upToFrames || space < 8192) break

            var madeProgress = false
            if (!inputEOS) {
                for (attempt in 0 until 8) {
                    val inIdx = dec.dequeueInputBuffer(0L)
                    if (inIdx < 0) break
                    val buf = dec.getInputBuffer(inIdx) ?: break
                    val size = ext.readSampleData(buf, 0)
                    if (size < 0) {
                        dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inputEOS = true
                        madeProgress = true
                        break
                    } else {
                        val pts = ext.sampleTime.coerceAtLeast(0L)
                        dec.queueInputBuffer(inIdx, 0, size, pts, 0)
                        ext.advance()
                        madeProgress = true
                    }
                }
            }

            while (!outputEOS) {
                val waitUs = if (madeProgress) 0L else 1_500L
                val outIdx = dec.dequeueOutputBuffer(info, waitUs)
                madeProgress = false
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        eosTryAgainCount = 0
                        stalledCount = 0
                        val outFmt = dec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                            sourceSampleRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        }
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                            sourceChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            sourcePcmEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inputEOS) {
                            eosTryAgainCount++
                            if (eosTryAgainCount >= 25) {
                                outputEOS = true
                                synchronized(ringLock) { isEOF = true }
                            }
                        } else {
                            stalledCount++
                            if (stalledCount >= 500) {
                                outputEOS = true
                                synchronized(ringLock) { isEOF = true }
                            }
                        }
                        break
                    }
                    outIdx >= 0 -> {
                        eosTryAgainCount = 0
                        stalledCount = 0
                        val outBuf = dec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            if (syncPtsPending) {
                                syncPtsPending = false
                                val decodedStartFrame = (info.presentationTimeUs.coerceAtLeast(0L) * targetSampleRate.toLong() + 500_000L) / 1_000_000L
                                if (decodedStartFrame < targetStartFrame) {
                                    pendingSkipFrames = targetStartFrame - decodedStartFrame
                                } else if (decodedStartFrame > targetStartFrame) {
                                    synchronized(ringLock) {
                                        if (availableFrames == 0) {
                                            bufferStartFrame = decodedStartFrame
                                            decoderNextFrame = decodedStartFrame
                                        }
                                    }
                                }
                            }
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            writeDecodedToRing(outBuf, info.size)
                        }
                        dec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                            outputEOS = true
                            synchronized(ringLock) { isEOF = true }
                        } else {
                            val (curAvailAfter, spaceAfter) = synchronized(ringLock) {
                                availableFrames to (capacity - availableFrames)
                            }
                            if (curAvailAfter >= upToFrames || spaceAfter < 8192) break
                        }
                    }
                }
            }
        }
    }

    private fun writeDecodedToRing(buf: ByteBuffer, byteSize: Int) {
        val ch = max(1, sourceChannels)
        val isFloat = sourcePcmEncoding == AudioFormat.ENCODING_PCM_FLOAT
        val bytesPerSample = if (isFloat) 4 else 2
        val srcFrames = byteSize / (bytesPerSample * ch)
        if (srcFrames <= 0) return

        // Fast path: 16-bit stereo at exact targetSampleRate (zero extra array allocations)
        if (!isFloat && ch == 2 && sourceSampleRate == targetSampleRate) {
            val sb = buf.asShortBuffer()
            val skip = min(pendingSkipFrames, srcFrames.toLong()).toInt()
            if (skip > 0) {
                pendingSkipFrames -= skip.toLong()
                sb.position(skip * 2)
            }
            val count = srcFrames - skip
            if (count <= 0) return
            val scale = 1f / 32768f
            synchronized(ringLock) {
                val writable = min(count, capacity - availableFrames)
                for (i in 0 until writable) {
                    ringL[writeIndex] = sb.get().toFloat() * scale
                    ringR[writeIndex] = sb.get().toFloat() * scale
                    writeIndex++
                    if (writeIndex >= capacity) writeIndex = 0
                }
                availableFrames += writable
                decoderNextFrame += writable.toLong()
            }
            return
        }

        val (dstL, dstR) = decodeToStereoFloatContinuous(buf, srcFrames, ch, isFloat, sourceSampleRate, targetSampleRate)
        val skip = min(pendingSkipFrames, dstL.size.toLong()).toInt()
        if (skip > 0) pendingSkipFrames -= skip.toLong()
        val count = dstL.size - skip
        if (count <= 0) return

        synchronized(ringLock) {
            val writable = min(count, capacity - availableFrames)
            for (i in 0 until writable) {
                ringL[writeIndex] = dstL[skip + i]
                ringR[writeIndex] = dstR[skip + i]
                writeIndex++
                if (writeIndex >= capacity) writeIndex = 0
            }
            availableFrames += writable
            decoderNextFrame += writable.toLong()
        }
    }

    private fun decodeToStereoFloatContinuous(
        buf: ByteBuffer,
        srcFrames: Int,
        ch: Int,
        isFloat: Boolean,
        srcRate: Int,
        dstRate: Int,
    ): Pair<FloatArray, FloatArray> {
        val rawL = FloatArray(srcFrames)
        val rawR = FloatArray(srcFrames)
        if (isFloat) {
            val fb = buf.asFloatBuffer()
            for (i in 0 until srcFrames) {
                val l = fb.get()
                val r = if (ch > 1) fb.get() else l
                for (extra in 2 until ch) fb.get()
                rawL[i] = l
                rawR[i] = r
            }
        } else {
            val sb = buf.asShortBuffer()
            val scale = 1f / 32768f
            for (i in 0 until srcFrames) {
                val l = sb.get().toFloat() * scale
                val r = if (ch > 1) sb.get().toFloat() * scale else l
                for (extra in 2 until ch) sb.get()
                rawL[i] = l
                rawR[i] = r
            }
        }

        if (srcRate == dstRate || srcRate <= 0) {
            return rawL to rawR
        }

        val ratio = srcRate.toDouble() / dstRate.toDouble()
        val srcLimit = srcFrames.toDouble()
        var n = 0
        while (resamplePhase + n * ratio < srcLimit) {
            n++
        }
        val outL = FloatArray(n)
        val outR = FloatArray(n)
        for (i in 0 until n) {
            val p = resamplePhase + i * ratio
            val idx0 = p.toInt().coerceIn(0, srcFrames - 1)
            val idx1 = min(idx0 + 1, srcFrames - 1)
            val frac = (p - idx0).toFloat()
            outL[i] = rawL[idx0] + (rawL[idx1] - rawL[idx0]) * frac
            outR[i] = rawR[idx0] + (rawR[idx1] - rawR[idx0]) * frac
        }
        resamplePhase = (resamplePhase + n * ratio) - srcLimit
        return outL to outR
    }

    fun prepareLoopHead(startFrame: Long, lengthFrames: Int) {
        if (lengthFrames <= 0) {
            clearLoopHead()
            return
        }
        val tempExt = MediaExtractor()
        var tempDec: MediaCodec? = null
        try {
            tempExt.setDataSource(file.absolutePath)
            var trackIdx = -1
            var fmt: MediaFormat? = null
            for (i in 0 until tempExt.trackCount) {
                val f = tempExt.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIdx = i
                    fmt = f
                    break
                }
            }
            if (trackIdx < 0 || fmt == null) {
                clearLoopHead()
                return
            }
            tempExt.selectTrack(trackIdx)
            var sRate = if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE) else targetSampleRate
            var sCh = if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 2
            var sEnc = AudioFormat.ENCODING_PCM_16BIT
            val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
            tempDec = dec
            dec.configure(fmt, null, null, 0)
            dec.start()

            val targetUs = (max(0L, startFrame) * 1_000_000L) / targetSampleRate.toLong()
            tempExt.seekTo(targetUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val headL = FloatArray(lengthFrames)
            val headR = FloatArray(lengthFrames)
            var filled = 0
            var inEOS = false
            var outEOS = false
            var skipRemaining = 0L
            var ptsTrimPending = true
            var eosRetries = 0
            val info = MediaCodec.BufferInfo()

            while (filled < lengthFrames && !outEOS) {
                if (!inEOS) {
                    for (a in 0 until 6) {
                        val inIdx = dec.dequeueInputBuffer(0L)
                        if (inIdx < 0) break
                        val buf = dec.getInputBuffer(inIdx) ?: break
                        val sz = tempExt.readSampleData(buf, 0)
                        if (sz < 0) {
                            dec.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inEOS = true
                            break
                        } else {
                            dec.queueInputBuffer(inIdx, 0, sz, tempExt.sampleTime.coerceAtLeast(0L), 0)
                            tempExt.advance()
                        }
                    }
                }

                val outIdx = dec.dequeueOutputBuffer(info, 2_000L)
                when {
                    outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val outFmt = dec.outputFormat
                        if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) sCh = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                            sEnc = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                        }
                    }
                    outIdx == MediaCodec.INFO_TRY_AGAIN_LATER -> {
                        if (inEOS) {
                            eosRetries++
                            if (eosRetries >= 25) outEOS = true
                        }
                    }
                    outIdx >= 0 -> {
                        eosRetries = 0
                        val outBuf = dec.getOutputBuffer(outIdx)
                        if (outBuf != null && info.size > 0) {
                            if (ptsTrimPending) {
                                ptsTrimPending = false
                                val decodedStart = (info.presentationTimeUs.coerceAtLeast(0L) * targetSampleRate.toLong() + 500_000L) / 1_000_000L
                                if (decodedStart < startFrame) {
                                    skipRemaining = startFrame - decodedStart
                                }
                            }
                            outBuf.position(info.offset)
                            outBuf.limit(info.offset + info.size)
                            outBuf.order(ByteOrder.LITTLE_ENDIAN)
                            val ch = max(1, sCh)
                            val isFloat = sEnc == AudioFormat.ENCODING_PCM_FLOAT
                            val srcFrames = info.size / ((if (isFloat) 4 else 2) * ch)
                            if (srcFrames > 0) {
                                val (srcL, srcR) = decodeToStereoFloat(outBuf, srcFrames, ch, isFloat, sRate, targetSampleRate)
                                val skip = min(skipRemaining, srcL.size.toLong()).toInt()
                                skipRemaining -= skip.toLong()
                                val toCopy = min(lengthFrames - filled, srcL.size - skip)
                                for (i in 0 until toCopy) {
                                    headL[filled + i] = srcL[skip + i]
                                    headR[filled + i] = srcR[skip + i]
                                }
                                filled += toCopy
                            }
                        }
                        dec.releaseOutputBuffer(outIdx, false)
                        if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outEOS = true
                    }
                }
            }

            synchronized(ringLock) {
                loopHeadStartFrame = startFrame
                loopHeadCount = filled
                loopHeadL = headL
                loopHeadR = headR
            }
        } catch (_: Throwable) {
            clearLoopHead()
        } finally {
            runCatching { tempDec?.stop() }
            runCatching { tempDec?.release() }
            runCatching { tempExt.release() }
        }
    }

    fun readFrames(atSongFrame: Long, outL: FloatArray, outR: FloatArray, dstOffset: Int, count: Int) {
        for (i in 0 until count) {
            outL[dstOffset + i] = 0f
            outR[dstOffset + i] = 0f
        }
        synchronized(ringLock) {
            val inHead = loopHeadStartFrame >= 0L &&
                loopHeadCount > 0 &&
                atSongFrame >= loopHeadStartFrame &&
                atSongFrame < loopHeadStartFrame + loopHeadCount.toLong()
            val ringCovers = availableFrames > 0 &&
                atSongFrame >= bufferStartFrame &&
                atSongFrame < bufferStartFrame + availableFrames.toLong()

            if (inHead && !ringCovers) {
                val headOffset = (atSongFrame - loopHeadStartFrame).toInt()
                val fromHead = min(count, loopHeadCount - headOffset)
                for (i in 0 until fromHead) {
                    outL[dstOffset + i] = loopHeadL[headOffset + i]
                    outR[dstOffset + i] = loopHeadR[headOffset + i]
                }
                if (fromHead == count) return
                readFromRingLocked(
                    atSongFrame = atSongFrame + fromHead.toLong(),
                    outL = outL,
                    outR = outR,
                    dstOffset = dstOffset + fromHead,
                    count = count - fromHead,
                )
                return
            }

            readFromRingLocked(atSongFrame, outL, outR, dstOffset, count)
        }
    }

    private fun readFromRingLocked(atSongFrame: Long, outL: FloatArray, outR: FloatArray, dstOffset: Int, count: Int) {
        if (atSongFrame > bufferStartFrame) {
            val skipLong = atSongFrame - bufferStartFrame
            if (skipLong >= availableFrames.toLong()) {
                readIndex = writeIndex
                availableFrames = 0
                bufferStartFrame = decoderNextFrame
                return
            }
            val skip = skipLong.toInt()
            readIndex = (readIndex + skip) % capacity
            availableFrames -= skip
            bufferStartFrame = atSongFrame
        }

        val leadOffset: Int
        if (atSongFrame < bufferStartFrame) {
            val lead = (bufferStartFrame - atSongFrame).toInt()
            if (lead >= count) return
            leadOffset = lead
        } else {
            leadOffset = 0
        }

        val avail = min(count - leadOffset, availableFrames)
        for (i in 0 until avail) {
            outL[dstOffset + leadOffset + i] = ringL[readIndex]
            outR[dstOffset + leadOffset + i] = ringR[readIndex]
            readIndex++
            if (readIndex >= capacity) readIndex = 0
        }
        availableFrames -= avail
        bufferStartFrame += avail.toLong()
    }

    companion object {
        fun probeSampleRate(m4aFile: File): Int? {
            val extractor = MediaExtractor()
            return try {
                extractor.setDataSource(m4aFile.absolutePath)
                for (i in 0 until extractor.trackCount) {
                    val f = extractor.getTrackFormat(i)
                    val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                    if (mime.startsWith("audio/") && f.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        val rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        if (rate in 22050..96000) return rate
                    }
                }
                null
            } catch (_: Throwable) {
                null
            } finally {
                runCatching { extractor.release() }
            }
        }

        private fun decodeToStereoFloat(
            buf: ByteBuffer,
            srcFrames: Int,
            ch: Int,
            isFloat: Boolean,
            srcRate: Int,
            dstRate: Int,
        ): Pair<FloatArray, FloatArray> {
            val rawL = FloatArray(srcFrames)
            val rawR = FloatArray(srcFrames)
            if (isFloat) {
                val fb = buf.asFloatBuffer()
                for (i in 0 until srcFrames) {
                    val l = fb.get()
                    val r = if (ch > 1) fb.get() else l
                    for (extra in 2 until ch) fb.get()
                    rawL[i] = l
                    rawR[i] = r
                }
            } else {
                val sb = buf.asShortBuffer()
                val scale = 1f / 32768f
                for (i in 0 until srcFrames) {
                    val l = sb.get().toFloat() * scale
                    val r = if (ch > 1) sb.get().toFloat() * scale else l
                    for (extra in 2 until ch) sb.get()
                    rawL[i] = l
                    rawR[i] = r
                }
            }

            if (srcRate == dstRate || srcRate <= 0) {
                return rawL to rawR
            }

            val ratio = srcRate.toDouble() / dstRate.toDouble()
            val dstFrames = max(1, (srcFrames / ratio).toInt())
            val outL = FloatArray(dstFrames)
            val outR = FloatArray(dstFrames)
            for (i in 0 until dstFrames) {
                val p = i * ratio
                val idx0 = p.toInt().coerceIn(0, srcFrames - 1)
                val idx1 = min(idx0 + 1, srcFrames - 1)
                val frac = (p - idx0).toFloat()
                outL[i] = rawL[idx0] + (rawL[idx1] - rawL[idx0]) * frac
                outR[i] = rawR[idx0] + (rawR[idx1] - rawR[idx0]) * frac
            }
            return outL to outR
        }
    }
}

private class MixerRenderState {
    val lock = Any()
    var stems: List<StreamingAacStemBuffer> = emptyList()
    var gainL = FloatArray(0)
    var gainR = FloatArray(0)
    var currentGainL = FloatArray(0)
    var currentGainR = FloatArray(0)
    var peakL = FloatArray(0)
    var peakR = FloatArray(0)
    var localPeaksL = FloatArray(0)
    var localPeaksR = FloatArray(0)
    var masterGain = 1.0f
    var currentMasterGain = 1.0f
    var masterPeakL = 0f
    var masterPeakR = 0f

    var isPlaying = false
    var currentFrame = 0L
    var totalFrames = 0L
    var loopEnabled = false
    var loopStartFrame = 0L
    var loopEndFrame = 0L
    var loopHeadFrames = 0
    var pendingLoopSeekFrame: Long? = null
    var resumeAfterLoopSeek = false
    var reachedSongEnd = false

    private val scratchL = FloatArray(2048)
    private val scratchR = FloatArray(2048)
    private val mixL = FloatArray(2048)
    private val mixR = FloatArray(2048)

    fun render(frameCount: Int, outInterleaved: FloatArray) {
        val count = min(frameCount, scratchL.size)
        for (i in 0 until count) {
            mixL[i] = 0f
            mixR[i] = 0f
        }
        for (i in 0 until count * 2) {
            outInterleaved[i] = 0f
        }

        val playing: Boolean
        val stemList: List<StreamingAacStemBuffer>
        val stemCount: Int
        val mTargetGain: Float
        val curFrame: Long
        val totFrames: Long
        val loopOn: Boolean
        val lStart: Long
        val lEnd: Long
        val lHeadFrames: Int
        val existingPendingSeek: Long?

        synchronized(lock) {
            playing = isPlaying
            stemList = stems
            stemCount = stemList.size
            mTargetGain = masterGain
            curFrame = currentFrame
            totFrames = totalFrames
            loopOn = loopEnabled
            lStart = loopStartFrame
            lEnd = loopEndFrame
            lHeadFrames = loopHeadFrames
            existingPendingSeek = pendingLoopSeekFrame

            if (!playing || stemCount == 0) return

            val effectiveLoopEnd = if (totFrames > 0L) min(lEnd, totFrames) else lEnd
            val isLoopValid = loopOn && effectiveLoopEnd > lStart + 100L

            if (isLoopValid && curFrame >= effectiveLoopEnd) {
                val allReady = stemList.all { it.hasLoopHead(lStart) }
                if (!allReady) {
                    isPlaying = false
                    currentFrame = lStart
                    pendingLoopSeekFrame = lStart
                    resumeAfterLoopSeek = true
                    return
                }
            } else if (!isLoopValid && totFrames > 0L && curFrame >= totFrames) {
                isPlaying = false
                reachedSongEnd = true
                return
            }
        }

        val effectiveLoopEnd = if (totFrames > 0L) min(lEnd, totFrames) else lEnd
        val isLoopValid = loopOn && effectiveLoopEnd > lStart + 100L

        var modeType = 0 // 0 = full, 1 = split, 2 = partialAndPause
        var firstStart = curFrame
        var firstCount = count
        var secondStart = lStart
        var secondCount = 0
        var nextFrame = curFrame + count.toLong()
        var scheduleTailSeek: Long? = null

        if (isLoopValid && curFrame >= effectiveLoopEnd) {
            val tailFrame = lStart + min(lHeadFrames, (effectiveLoopEnd - lStart).toInt()).toLong()
            firstStart = lStart
            firstCount = count
            nextFrame = lStart + count.toLong()
            if (existingPendingSeek == null) scheduleTailSeek = tailFrame
        } else if (isLoopValid && curFrame < effectiveLoopEnd && curFrame + count.toLong() > effectiveLoopEnd) {
            firstCount = (effectiveLoopEnd - curFrame).toInt()
            secondCount = count - firstCount
            val allReady = stemList.all { it.hasLoopHead(lStart) }
            if (allReady) {
                modeType = 1
                val tailFrame = lStart + min(lHeadFrames, (effectiveLoopEnd - lStart).toInt()).toLong()
                secondStart = lStart
                nextFrame = lStart + secondCount.toLong()
                if (existingPendingSeek == null) scheduleTailSeek = tailFrame
            } else {
                modeType = 2
            }
        }

        val activeFrames = if (modeType == 2) firstCount else count
        val invCount = if (activeFrames > 0) 1.0f / activeFrames.toFloat() else 1.0f

        for (idx in 0 until stemCount) {
            when (modeType) {
                0 -> stemList[idx].readFrames(firstStart, scratchL, scratchR, 0, count)
                1 -> {
                    stemList[idx].readFrames(firstStart, scratchL, scratchR, 0, firstCount)
                    stemList[idx].readFrames(secondStart, scratchL, scratchR, firstCount, secondCount)
                }
                else -> stemList[idx].readFrames(firstStart, scratchL, scratchR, 0, firstCount)
            }

            val startGL = currentGainL[idx]
            val startGR = currentGainR[idx]
            val endGL = gainL[idx]
            val endGR = gainR[idx]
            if (startGL <= 0.0001f && endGL <= 0.0001f && startGR <= 0.0001f && endGR <= 0.0001f) {
                localPeaksL[idx] = 0f
                localPeaksR[idx] = 0f
                currentGainL[idx] = endGL
                currentGainR[idx] = endGR
                continue
            }

            val stepGL = (endGL - startGL) * invCount
            val stepGR = (endGR - startGR) * invCount
            var gL = startGL
            var gR = startGR
            var pL = 0f
            var pR = 0f
            for (i in 0 until activeFrames) {
                gL += stepGL
                gR += stepGR
                val vL = scratchL[i] * gL
                val vR = scratchR[i] * gR
                mixL[i] += vL
                mixR[i] += vR
                val aL = abs(vL)
                val aR = abs(vR)
                if (aL > pL) pL = aL
                if (aR > pR) pR = aR
            }
            currentGainL[idx] = endGL
            currentGainR[idx] = endGR
            localPeaksL[idx] = min(1f, pL)
            localPeaksR[idx] = min(1f, pR)
        }

        if (modeType == 1) {
            val fadeOut = min(32, firstCount)
            if (fadeOut > 0) {
                val denom = fadeOut.toFloat()
                for (k in 0 until fadeOut) {
                    val idx = firstCount - fadeOut + k
                    val w = (fadeOut - 1 - k).toFloat() / denom
                    mixL[idx] *= w
                    mixR[idx] *= w
                }
            }
            val fadeIn = min(32, secondCount)
            if (fadeIn > 0) {
                val denom = fadeIn.toFloat()
                for (k in 0 until fadeIn) {
                    val idx = firstCount + k
                    val w = (k + 1).toFloat() / denom
                    mixL[idx] *= w
                    mixR[idx] *= w
                }
            }
        }

        val startMG = currentMasterGain
        val stepMG = (mTargetGain - startMG) * invCount
        var mG = startMG
        var mPeakL = 0f
        var mPeakR = 0f
        for (i in 0 until count) {
            mG += stepMG
            var l = mixL[i] * mG
            var r = mixR[i] * mG
            if (l > 0.95f) l = 0.95f + 0.05f * tanh((l - 0.95f) / 0.05f) else if (l < -0.95f) l = -0.95f - 0.05f * tanh((-l - 0.95f) / 0.05f)
            if (r > 0.95f) r = 0.95f + 0.05f * tanh((r - 0.95f) / 0.05f) else if (r < -0.95f) r = -0.95f - 0.05f * tanh((-r - 0.95f) / 0.05f)
            outInterleaved[i * 2] = l
            outInterleaved[i * 2 + 1] = r
            val aL = abs(l)
            val aR = abs(r)
            if (aL > mPeakL) mPeakL = aL
            if (aR > mPeakR) mPeakR = aR
        }
        currentMasterGain = mTargetGain

        synchronized(lock) {
            for (idx in 0 until min(stemCount, peakL.size)) {
                if (localPeaksL[idx] > peakL[idx]) peakL[idx] = localPeaksL[idx]
                if (localPeaksR[idx] > peakR[idx]) peakR[idx] = localPeaksR[idx]
            }
            val cML = min(1f, mPeakL)
            val cMR = min(1f, mPeakR)
            if (cML > masterPeakL) masterPeakL = cML
            if (cMR > masterPeakR) masterPeakR = cMR

            when (modeType) {
                0, 1 -> {
                    if (isPlaying) currentFrame = nextFrame
                    if (scheduleTailSeek != null && pendingLoopSeekFrame == null) {
                        pendingLoopSeekFrame = scheduleTailSeek
                    }
                }
                else -> {
                    isPlaying = false
                    currentFrame = lStart
                    pendingLoopSeekFrame = lStart
                    resumeAfterLoopSeek = true
                }
            }
        }
    }
}

class PracticeAudioEngine(
    private val store: PracticeAudioStore,
) {
    data class LoadedStem(
        val descriptor: PracticeStemDescriptor,
        val meter: PracticeStereoMeter = PracticeStereoMeter(),
    ) {
        val id: String get() = descriptor.id
    }

    @Volatile
    var sampleRate: Int = AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC)
        .takeIf { it in 22050..96000 } ?: 44100
        private set

    companion object {
        private const val RENDER_CHUNK_FRAMES = 1024

        /** PeanutButter fader calibration: 0.0 = -inf, 0.80 = 0.0 dB (1.0x gain), 1.0 = +6.0 dB (2.0x gain). */
        fun faderToGain(norm: Float): Float {
            val clamped = norm.coerceIn(0f, 1f)
            if (clamped <= 0.005f) return 0f
            if (clamped <= 0.80f) {
                val t = clamped / 0.80f
                return t.pow(2.0f)
            }
            val extra = (clamped - 0.80f) / 0.20f
            return 1.0f + extra
        }
    }

    private val _stems = MutableStateFlow<List<LoadedStem>>(emptyList())
    val stems: StateFlow<List<LoadedStem>> = _stems.asStateFlow()

    private val _mixState = MutableStateFlow(PracticeSongMixState())
    val mixState: StateFlow<PracticeSongMixState> = _mixState.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _isLoadingAudio = MutableStateFlow(false)
    val isLoadingAudio: StateFlow<Boolean> = _isLoadingAudio.asStateFlow()

    private val _duration = MutableStateFlow(0.0)
    val duration: StateFlow<Double> = _duration.asStateFlow()

    private val _isLoopingSection = MutableStateFlow(false)
    val isLoopingSection: StateFlow<Boolean> = _isLoopingSection.asStateFlow()

    private val _activeLoopSection = MutableStateFlow<ArrangementSectionRef?>(null)
    val activeLoopSection: StateFlow<ArrangementSectionRef?> = _activeLoopSection.asStateFlow()

    private val _loadedSongManifest = MutableStateFlow<PracticeSongManifest?>(null)
    val loadedSongManifest: StateFlow<PracticeSongManifest?> = _loadedSongManifest.asStateFlow()

    val playhead = PracticePlayheadClock()
    val masterMeter = PracticeStereoMeter()

    var onPlaybackUpdate: ((Double, Boolean) -> Unit)? = null

    private var loadedSetlistId: String? = null
    private var sections: List<ArrangementSectionRef> = emptyList()
    private val renderState = MixerRenderState()

    private val decoderExecutor = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "JellyPracticeDecoder").apply { isDaemon = true }
    }
    private val loadExecutor = Executors.newSingleThreadExecutor { r ->
        Thread(r, "JellyPracticeLoader").apply { isDaemon = true }
    }
    private val refillPool = Executors.newFixedThreadPool(6) { r ->
        Thread(r, "JellyStemWorker").apply { isDaemon = true }
    }
    private var decoderFuture: ScheduledFuture<*>? = null
    private val genLock = Any()
    private var seekGeneration = 0
    private var loadGeneration = 0
    private var loopGeneration = 0
    @Volatile
    private var pendingPlayAfterLoad = false

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var meterJob: Job? = null
    private var audioThread: Thread? = null
    @Volatile
    private var audioThreadRunning = false
    private var audioTrack: AudioTrack? = null

    private var smoothedStemPeakL = FloatArray(0)
    private var smoothedStemPeakR = FloatArray(0)
    private var smoothedMasterPeakL = 0f
    private var smoothedMasterPeakR = 0f
    private var displayTickCount = 0

    fun loadSong(
        setlistId: String,
        manifest: PracticeSongManifest,
        sections: List<ArrangementSectionRef>,
    ) {
        stopAndUnload()

        loadedSetlistId = setlistId
        _loadedSongManifest.value = manifest
        this.sections = sections
        val dur = max(1.0, manifest.duration)
        _duration.value = dur
        playhead.currentTime = 0.0
        _isLoopingSection.value = false
        _activeLoopSection.value = null
        pendingPlayAfterLoad = false

        var savedMix = store.loadMixState(setlistId, manifest.songId)
        val updatedStemsMap = savedMix.stemsById.toMutableMap()

        val firstM4a = manifest.stems
            .map { store.stemFile(setlistId, manifest.songId, it.id) }
            .firstOrNull { it.exists() }
        val probedRate = firstM4a?.let { StreamingAacStemBuffer.probeSampleRate(it) }
        if (probedRate != null) {
            sampleRate = probedRate
        }

        val loaded = mutableListOf<LoadedStem>()
        val stemFiles = mutableListOf<File>()
        for (desc in PracticeStemNaming.sortStems(manifest.stems)) {
            val m4aFile = store.stemFile(setlistId, manifest.songId, desc.id)
            if (!m4aFile.exists()) continue
            if (updatedStemsMap[desc.id] == null) {
                updatedStemsMap[desc.id] = PracticeStemMixState(
                    volume = desc.defaultVolume,
                    pan = desc.defaultPan,
                    isMuted = false,
                    isSoloed = false,
                )
            }
            loaded.add(LoadedStem(descriptor = desc))
            stemFiles.add(m4aFile)
        }
        savedMix = savedMix.copy(stemsById = updatedStemsMap)

        _mixState.value = savedMix
        _stems.value = loaded
        smoothedStemPeakL = FloatArray(loaded.size)
        smoothedStemPeakR = FloatArray(loaded.size)
        smoothedMasterPeakL = 0f
        smoothedMasterPeakR = 0f
        _isLoadingAudio.value = stemFiles.isNotEmpty()
        onPlaybackUpdate?.invoke(0.0, false)

        if (stemFiles.isEmpty()) return

        val myLoadGen = synchronized(genLock) { ++loadGeneration }
        val prefillFrames = sampleRate * 3
        val mGain = faderToGain(savedMix.masterVolume)
        val activeRate = sampleRate

        loadExecutor.execute {
            val buffers = mutableListOf<StreamingAacStemBuffer>()
            try {
                val t0 = System.nanoTime()
                val futures = stemFiles.map { m4aFile ->
                    refillPool.submit<StreamingAacStemBuffer> {
                        val buf = StreamingAacStemBuffer(m4aFile, activeRate, capacitySeconds = 6.0)
                        if (synchronized(genLock) { loadGeneration } == myLoadGen) {
                            buf.seekAndPrefill(0L, prefillFrames)
                        }
                        buf
                    }
                }
                for (f in futures) {
                    buffers.add(f.get())
                }

                if (synchronized(genLock) { loadGeneration } != myLoadGen) {
                    buffers.forEach { it.release() }
                    return@execute
                }

                val elapsedMs = (System.nanoTime() - t0) / 1_000_000L
                Log.i("PracticeAudioEngine", "Loaded ${buffers.size} stems in ${elapsedMs}ms at ${activeRate}Hz")

                synchronized(renderState.lock) {
                    renderState.stems = buffers
                    renderState.gainL = FloatArray(buffers.size) { 1f }
                    renderState.gainR = FloatArray(buffers.size) { 1f }
                    renderState.currentGainL = FloatArray(buffers.size) { 1f }
                    renderState.currentGainR = FloatArray(buffers.size) { 1f }
                    renderState.peakL = FloatArray(buffers.size)
                    renderState.peakR = FloatArray(buffers.size)
                    renderState.localPeaksL = FloatArray(buffers.size)
                    renderState.localPeaksR = FloatArray(buffers.size)
                    renderState.isPlaying = false
                    renderState.currentFrame = 0L
                    renderState.totalFrames = (dur * activeRate).toLong()
                    renderState.loopEnabled = false
                    renderState.loopStartFrame = 0L
                    renderState.loopEndFrame = 0L
                    renderState.loopHeadFrames = 0
                    renderState.pendingLoopSeekFrame = null
                    renderState.resumeAfterLoopSeek = false
                    renderState.reachedSongEnd = false
                    renderState.masterGain = mGain
                    renderState.currentMasterGain = mGain
                }
            } catch (t: Throwable) {
                Log.e("PracticeAudioEngine", "loadSong error", t)
                buffers.forEach { it.release() }
            } finally {
                scope.launch {
                    if (synchronized(genLock) { loadGeneration } == myLoadGen) {
                        applyAllStemMixStates()
                        _isLoadingAudio.value = false
                        if (pendingPlayAfterLoad) {
                            pendingPlayAfterLoad = false
                            play()
                        }
                    }
                }
            }
        }
    }

    fun stopAndUnload() {
        pendingPlayAfterLoad = false
        pause()
        synchronized(genLock) {
            seekGeneration++
            loadGeneration++
            loopGeneration++
        }
        val oldStems: List<StreamingAacStemBuffer>
        synchronized(renderState.lock) {
            oldStems = renderState.stems
            renderState.stems = emptyList()
            renderState.gainL = FloatArray(0)
            renderState.gainR = FloatArray(0)
            renderState.peakL = FloatArray(0)
            renderState.peakR = FloatArray(0)
            renderState.isPlaying = false
            renderState.currentFrame = 0L
            renderState.totalFrames = 0L
            renderState.loopEnabled = false
            renderState.loopStartFrame = 0L
            renderState.loopEndFrame = 0L
            renderState.loopHeadFrames = 0
            renderState.pendingLoopSeekFrame = null
            renderState.resumeAfterLoopSeek = false
        }
        loadExecutor.execute {
            oldStems.forEach { it.release() }
        }

        _isLoadingAudio.value = false
        _stems.value = emptyList()
        _loadedSongManifest.value = null
        loadedSetlistId = null
        sections = emptyList()
        playhead.currentTime = 0.0
        _duration.value = 0.0
        _isLoopingSection.value = false
        _activeLoopSection.value = null
        zeroAllMeters()
    }

    fun togglePlayPause() {
        if (_isPlaying.value) pause() else play()
    }

    fun play() {
        if (_stems.value.isEmpty() || _isPlaying.value) return
        if (_isLoadingAudio.value) {
            pendingPlayAfterLoad = true
            return
        }
        ensureAudioTrackStarted()
        synchronized(renderState.lock) {
            renderState.isPlaying = true
            renderState.reachedSongEnd = false
        }
        _isPlaying.value = true
        startDecoderLoop()
        startMeterTicker()
        onPlaybackUpdate?.invoke(playhead.currentTime, true)
    }

    fun pause() {
        pendingPlayAfterLoad = false
        val frame = synchronized(renderState.lock) {
            renderState.isPlaying = false
            renderState.currentFrame
        }
        val wasPlaying = _isPlaying.value
        _isPlaying.value = false
        stopDecoderLoop()
        stopMeterTicker()
        stopAudioTrack()
        playhead.currentTime = frame.toDouble() / sampleRate.toDouble()
        zeroAllMeters()
        if (wasPlaying) {
            onPlaybackUpdate?.invoke(playhead.currentTime, false)
        }
    }

    fun seek(time: Double) {
        if (_isLoadingAudio.value) return
        val clamped = time.coerceIn(0.0, _duration.value)
        val targetFrame = (clamped * sampleRate).toLong()

        val (wasPlaying, bufs) = synchronized(renderState.lock) {
            val was = renderState.isPlaying
            renderState.isPlaying = false
            renderState.currentFrame = targetFrame
            renderState.pendingLoopSeekFrame = null
            renderState.resumeAfterLoopSeek = false
            renderState.reachedSongEnd = false
            was to renderState.stems
        }

        val myGen = synchronized(genLock) { ++seekGeneration }
        val prefillFrames = sampleRate * 3
        loadExecutor.execute {
            val futures = bufs.map { buf ->
                refillPool.submit {
                    if (synchronized(genLock) { seekGeneration } != myGen) return@submit
                    buf.seekAndPrefill(targetFrame, prefillFrames)
                }
            }
            for (f in futures) {
                runCatching { f.get() }
            }
            if (wasPlaying && synchronized(genLock) { seekGeneration } == myGen) {
                synchronized(renderState.lock) { renderState.isPlaying = true }
            }
        }

        playhead.currentTime = clamped
        if (_isLoopingSection.value) {
            val targetSec = nearestSection(clamped)
            if (targetSec != null && targetSec.id != _activeLoopSection.value?.id) {
                setLoopSection(targetSec)
            }
        }
        onPlaybackUpdate?.invoke(clamped, _isPlaying.value)
    }

    fun jumpToSection(section: ArrangementSectionRef) {
        if (_isLoopingSection.value) {
            setLoopSection(section)
        }
        seek(section.startTime ?: 0.0)
    }

    fun toggleLoopSection() {
        val next = !_isLoopingSection.value
        _isLoopingSection.value = next
        if (next) {
            val exactFrame = synchronized(renderState.lock) { renderState.currentFrame }
            val exactTime = exactFrame.toDouble() / sampleRate.toDouble()
            val sec = nearestSection(exactTime) ?: sections.firstOrNull()
            setLoopSection(sec)
        } else {
            setLoopSection(null)
        }
        onPlaybackUpdate?.invoke(playhead.currentTime, _isPlaying.value)
    }

    private fun setLoopSection(section: ArrangementSectionRef?) {
        _activeLoopSection.value = section
        val myLoopGen = synchronized(genLock) { ++loopGeneration }
        val start = section?.startTime
        val rawEnd = section?.endTime
        if (section != null && start != null && rawEnd != null && rawEnd > start + 0.1) {
            val (totFrames, bufs) = synchronized(renderState.lock) {
                renderState.totalFrames to renderState.stems
            }
            val startFrame = max(0L, (start * sampleRate).toLong())
            val rawEndFrame = (rawEnd * sampleRate).toLong()
            val endFrame = if (totFrames > 0L) min(rawEndFrame, totFrames) else rawEndFrame
            if (endFrame <= startFrame + 100L) {
                setLoopSection(null)
                return
            }
            val headLen = min((sampleRate * 1.5).toInt(), (endFrame - startFrame).toInt())
            synchronized(renderState.lock) {
                renderState.loopEnabled = true
                renderState.loopStartFrame = startFrame
                renderState.loopEndFrame = endFrame
                renderState.loopHeadFrames = headLen
                renderState.pendingLoopSeekFrame = null
                renderState.resumeAfterLoopSeek = false
            }
            for (buf in bufs) {
                refillPool.execute {
                    if (synchronized(genLock) { loopGeneration } != myLoopGen) return@execute
                    buf.prepareLoopHead(startFrame, headLen)
                }
            }
        } else {
            val bufs = synchronized(renderState.lock) {
                renderState.loopEnabled = false
                renderState.loopStartFrame = 0L
                renderState.loopEndFrame = 0L
                renderState.loopHeadFrames = 0
                renderState.pendingLoopSeekFrame = null
                renderState.resumeAfterLoopSeek = false
                renderState.stems
            }
            loadExecutor.execute {
                bufs.forEach { it.clearLoopHead() }
            }
        }
    }

    fun setPlaybackSpeed(speed: Double) {
        val clamped = speed.coerceIn(0.5, 1.0)
        _mixState.value = _mixState.value.copy(playbackSpeed = clamped)
        applySpeedToAudioTrack(clamped)
        persistMixState()
        onPlaybackUpdate?.invoke(playhead.currentTime, _isPlaying.value)
    }

    fun applyAutoMix(preset: PracticeAutoMixPreset) {
        val cur = _mixState.value
        val map = cur.stemsById.toMutableMap()
        for (stem in _stems.value) {
            val existing = map[stem.id] ?: PracticeStemMixState(
                volume = stem.descriptor.defaultVolume,
                pan = stem.descriptor.defaultPan,
            )
            map[stem.id] = existing.copy(
                isSoloed = false,
                isMuted = preset.shouldMuteStem(stem.descriptor),
                volume = if (preset == PracticeAutoMixPreset.FULL) stem.descriptor.defaultVolume else existing.volume,
            )
        }
        _mixState.value = cur.copy(autoMixPreset = preset, stemsById = map)
        applyAllStemMixStates()
        persistMixState()
    }

    fun setMasterVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _mixState.value = _mixState.value.copy(masterVolume = clamped)
        val gain = faderToGain(clamped)
        synchronized(renderState.lock) { renderState.masterGain = gain }
        persistMixState()
    }

    fun setStemVolume(stemId: String, volume: Float, commit: Boolean) {
        val cur = _mixState.value
        val map = cur.stemsById.toMutableMap()
        val existing = map[stemId] ?: PracticeStemMixState()
        map[stemId] = existing.copy(volume = volume.coerceIn(0f, 1f))
        _mixState.value = cur.copy(autoMixPreset = PracticeAutoMixPreset.CUSTOM, stemsById = map)
        applyAllStemMixStates()
        if (commit) persistMixState()
    }

    fun setStemPan(stemId: String, pan: Float, commit: Boolean) {
        val cur = _mixState.value
        val map = cur.stemsById.toMutableMap()
        val existing = map[stemId] ?: PracticeStemMixState()
        map[stemId] = existing.copy(pan = pan.coerceIn(-1f, 1f))
        _mixState.value = cur.copy(stemsById = map)
        applyAllStemMixStates()
        if (commit) persistMixState()
    }

    fun toggleStemMute(stemId: String) {
        val cur = _mixState.value
        val map = cur.stemsById.toMutableMap()
        val existing = map[stemId] ?: PracticeStemMixState()
        map[stemId] = existing.copy(isMuted = !existing.isMuted)
        _mixState.value = cur.copy(autoMixPreset = PracticeAutoMixPreset.CUSTOM, stemsById = map)
        applyAllStemMixStates()
        persistMixState()
    }

    fun toggleStemSolo(stemId: String) {
        val cur = _mixState.value
        val map = cur.stemsById.toMutableMap()
        val existing = map[stemId] ?: PracticeStemMixState()
        map[stemId] = existing.copy(isSoloed = !existing.isSoloed)
        _mixState.value = cur.copy(autoMixPreset = PracticeAutoMixPreset.CUSTOM, stemsById = map)
        applyAllStemMixStates()
        persistMixState()
    }

    fun isStemEffectivelyDimmed(stemId: String): Boolean {
        val cur = _mixState.value
        val anySolo = cur.stemsById.values.any { it.isSoloed }
        val s = cur.stemsById[stemId] ?: PracticeStemMixState()
        val desc = _stems.value.firstOrNull { it.id == stemId }?.descriptor
        val isSoloSafe = desc != null && (desc.isClick || desc.isGuide)
        return if (anySolo) !(s.isSoloed || (isSoloSafe && !s.isMuted)) else s.isMuted
    }

    private fun applyAllStemMixStates() {
        val cur = _mixState.value
        val stemList = _stems.value
        val anySolo = cur.stemsById.values.any { it.isSoloed }
        val gL = FloatArray(stemList.size)
        val gR = FloatArray(stemList.size)

        for ((idx, stem) in stemList.withIndex()) {
            val s = cur.stemsById[stem.id] ?: PracticeStemMixState()
            val isSoloSafe = stem.descriptor.isClick || stem.descriptor.isGuide
            val audible = if (anySolo) (s.isSoloed || (isSoloSafe && !s.isMuted)) else !s.isMuted
            if (!audible) continue
            val baseGain = faderToGain(s.volume)
            val p = s.pan.coerceIn(-1f, 1f)
            gL[idx] = baseGain * (if (p > 0f) 1f - p else 1f)
            gR[idx] = baseGain * (if (p < 0f) 1f + p else 1f)
        }

        synchronized(renderState.lock) {
            if (renderState.gainL.size == gL.size) {
                renderState.gainL = gL
                renderState.gainR = gR
            }
        }
    }

    private fun persistMixState() {
        val setId = loadedSetlistId ?: return
        val songId = _loadedSongManifest.value?.songId ?: return
        store.saveMixState(_mixState.value, setId, songId)
    }

    private fun currentSection(time: Double): ArrangementSectionRef? =
        sections.firstOrNull { sec ->
            val start = sec.startTime
            val end = sec.endTime
            start != null && end != null && time >= start && time < end
        }

    private fun nearestSection(time: Double): ArrangementSectionRef? {
        currentSection(time)?.let { return it }
        currentSection(time + 0.05)?.let { return it }
        currentSection(max(0.0, time - 0.05))?.let { return it }
        return sections.minByOrNull { abs((it.startTime ?: 0.0) - time) }
    }

    private fun ensureAudioTrackStarted() {
        stopAudioTrack()
        val minBufBytes = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_FLOAT,
        ).coerceAtLeast(RENDER_CHUNK_FRAMES * 2 * 4 * 4)

        val builder = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_FLOAT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                    .build()
            )
            .setBufferSizeInBytes(max(minBufBytes, RENDER_CHUNK_FRAMES * 2 * 4 * 4))
            .setTransferMode(AudioTrack.MODE_STREAM)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            builder.setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
        }
        val track = builder.build()
        audioTrack = track
        if (abs(_mixState.value.playbackSpeed - 1.0) > 0.005) {
            applySpeedToAudioTrack(_mixState.value.playbackSpeed)
        }
        track.play()

        audioThreadRunning = true
        audioThread = Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO)
            val interleaved = FloatArray(RENDER_CHUNK_FRAMES * 2)
            while (audioThreadRunning) {
                renderState.render(RENDER_CHUNK_FRAMES, interleaved)
                val written = track.write(interleaved, 0, interleaved.size, AudioTrack.WRITE_BLOCKING)
                if (written < 0) break
            }
        }, "JellyPracticeAudio").apply { start() }
    }

    private fun applySpeedToAudioTrack(speed: Double) {
        val track = audioTrack ?: return
        runCatching {
            track.playbackParams = track.playbackParams
                .setSpeed(speed.toFloat().coerceIn(0.5f, 1.0f))
                .setPitch(1.0f)
        }
    }

    private fun stopAudioTrack() {
        audioThreadRunning = false
        runCatching { audioTrack?.pause() }
        runCatching { audioTrack?.flush() }
        runCatching { audioThread?.join(250) }
        audioThread = null
        runCatching { audioTrack?.stop() }
        runCatching { audioTrack?.release() }
        audioTrack = null
    }

    private fun startDecoderLoop() {
        stopDecoderLoop()
        val lowWater = sampleRate * 2
        val targetFill = sampleRate * 5
        decoderFuture = decoderExecutor.scheduleWithFixedDelay({
            val (bufs, loopSeek, resumeAfter, curFrame) = synchronized(renderState.lock) {
                val seek = renderState.pendingLoopSeekFrame
                val resume = renderState.resumeAfterLoopSeek
                renderState.pendingLoopSeekFrame = null
                renderState.resumeAfterLoopSeek = false
                Quad(renderState.stems, seek, resume, renderState.currentFrame)
            }
            if (loopSeek != null) {
                val futures = bufs.map { buf ->
                    refillPool.submit { buf.seekAndPrefill(loopSeek, targetFill) }
                }
                for (f in futures) {
                    runCatching { f.get() }
                }
                if (resumeAfter) {
                    synchronized(renderState.lock) { renderState.isPlaying = true }
                }
            } else {
                for (buf in bufs) {
                    if (buf.needsRefill(curFrame, lowWater) && !buf.isRefilling.get()) {
                        refillPool.execute {
                            buf.refillIfNeeded(curFrame, lowWater, targetFill)
                        }
                    }
                }
            }
        }, 0L, 40L, TimeUnit.MILLISECONDS)
    }

    private fun stopDecoderLoop() {
        decoderFuture?.cancel(false)
        decoderFuture = null
    }

    private fun startMeterTicker() {
        stopMeterTicker()
        displayTickCount = 0
        meterJob = scope.launch {
            var lastNs = System.nanoTime()
            while (isActive) {
                delay(16L)
                val nowNs = System.nanoTime()
                val dt = ((nowNs - lastNs).toFloat() / 1_000_000_000f).coerceIn(0.001f, 0.1f)
                lastNs = nowNs

                val frame: Long
                val ended: Boolean
                val rawPL: FloatArray
                val rawPR: FloatArray
                val rawML: Float
                val rawMR: Float

                synchronized(renderState.lock) {
                    frame = renderState.currentFrame
                    ended = renderState.reachedSongEnd
                    renderState.reachedSongEnd = false
                    rawPL = renderState.peakL.copyOf()
                    rawPR = renderState.peakR.copyOf()
                    renderState.peakL.fill(0f)
                    renderState.peakR.fill(0f)
                    rawML = renderState.masterPeakL
                    rawMR = renderState.masterPeakR
                    renderState.masterPeakL = 0f
                    renderState.masterPeakR = 0f
                }

                if (ended) {
                    pause()
                    seek(0.0)
                    return@launch
                }

                val frames60 = (dt * 60f).coerceIn(0.25f, 4.0f)
                val trackAttack = 1f - 0.20f.pow(frames60)
                val trackDecay = 0.82f.pow(frames60)
                val masterAttack = 1f - 0.22f.pow(frames60)
                val masterDecay = 0.86f.pow(frames60)

                val stemList = _stems.value
                for ((idx, stem) in stemList.withIndex()) {
                    val rL = if (idx < rawPL.size) rawPL[idx] else 0f
                    val rR = if (idx < rawPR.size) rawPR[idx] else 0f
                    val pL = if (idx < smoothedStemPeakL.size) smoothedStemPeakL[idx] else 0f
                    val pR = if (idx < smoothedStemPeakR.size) smoothedStemPeakR[idx] else 0f
                    if (rL == 0f && rR == 0f && pL == 0f && pR == 0f && stem.meter.left == 0f && stem.meter.right == 0f) {
                        continue
                    }
                    val tL = if (rL > 0.0005f) min(1f, rL.pow(0.62f)) else 0f
                    val tR = if (rR == rL) tL else if (rR > 0.0005f) min(1f, rR.pow(0.62f)) else 0f
                    val nL = if (tL >= pL) pL + (tL - pL) * trackAttack else pL * trackDecay
                    val nR = if (tR >= pR) pR + (tR - pR) * trackAttack else pR * trackDecay
                    val cL = if (nL < 0.004f) 0f else nL
                    val cR = if (nR < 0.004f) 0f else nR
                    if (idx < smoothedStemPeakL.size) smoothedStemPeakL[idx] = cL
                    if (idx < smoothedStemPeakR.size) smoothedStemPeakR[idx] = cR
                    stem.meter.update(cL, cR, dt)
                }

                val tML = if (rawML > 0.0005f) min(1f, rawML.pow(0.62f)) else 0f
                val tMR = if (rawMR > 0.0005f) min(1f, rawMR.pow(0.62f)) else 0f
                val nML = if (tML >= smoothedMasterPeakL) smoothedMasterPeakL + (tML - smoothedMasterPeakL) * masterAttack else smoothedMasterPeakL * masterDecay
                val nMR = if (tMR >= smoothedMasterPeakR) smoothedMasterPeakR + (tMR - smoothedMasterPeakR) * masterAttack else smoothedMasterPeakR * masterDecay
                smoothedMasterPeakL = if (nML < 0.004f) 0f else nML
                smoothedMasterPeakR = if (nMR < 0.004f) 0f else nMR
                masterMeter.update(smoothedMasterPeakL, smoothedMasterPeakR, dt)

                displayTickCount++
                if (displayTickCount % 2 == 0) {
                    val t = frame.toDouble() / sampleRate.toDouble()
                    playhead.currentTime = t
                    onPlaybackUpdate?.invoke(t, _isPlaying.value)
                }
            }
        }
    }

    private fun stopMeterTicker() {
        meterJob?.cancel()
        meterJob = null
    }

    private fun zeroAllMeters() {
        smoothedMasterPeakL = 0f
        smoothedMasterPeakR = 0f
        smoothedStemPeakL.fill(0f)
        smoothedStemPeakR.fill(0f)
        masterMeter.reset()
        _stems.value.forEach { it.meter.reset() }
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
