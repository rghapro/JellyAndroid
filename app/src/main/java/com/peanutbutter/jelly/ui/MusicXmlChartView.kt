package com.peanutbutter.jelly.ui

import android.annotation.SuppressLint
import android.graphics.Color
import android.util.Base64
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.peanutbutter.jelly.chartkit.MusicXmlSectionAnchor
import com.peanutbutter.jelly.chartkit.ResolvedChartSection
import com.peanutbutter.jelly.chartkit.SongChart
import com.peanutbutter.jelly.sync.JellySyncClient
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MusicXmlChartView(
    syncClient: JellySyncClient,
    chartKey: String,
    legacyFallbackSongId: String,
    musicXmlBytes: ByteArray,
    chart: SongChart,
    resolvedSections: List<ResolvedChartSection>,
    transposeSemitones: Int,
    darkTheme: Boolean,
    zoomScale: Double,
    activeSectionId: String?,
    manualScrollSectionId: String?,
    showAnnotations: Boolean,
    isEditingInk: Boolean,
    isEraserMode: Boolean = false,
    penColorArgb: Long = 0xFFFFB300L,
    undoNonce: Int = 0,
    clearNonce: Int = 0,
    onClearManualScroll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val clock by syncClient.transportClock.collectAsState()
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isPageReady by remember { mutableStateOf(false) }
    var webScrollY by remember { mutableIntStateOf(0) }

    val stateHolder = remember {
        object {
            var loadedChartKey: String? = null
            var loadedRevisionHash: String? = null
            var lastTranspose: Int = 0
            var lastDarkTheme: Boolean = true
            var lastZoomScale: Double = 1.0
            var lastHighlightSig: String = ""
            var lastScrolledSectionId: String? = null
            val pendingScripts = mutableListOf<String>()
        }
    }

    fun runJs(js: String) {
        val wv = webViewRef
        if (wv != null && isPageReady) {
            wv.evaluateJavascript(js, null)
        } else {
            stateHolder.pendingScripts.add(js)
        }
    }

    fun resolveAnchor(sectionId: String): MusicXmlSectionAnchor? {
        chart.musicXmlSectionAnchors.firstOrNull { it.arrangementSectionId == sectionId }?.let { return it }
        val arrName = resolvedSections.firstOrNull { it.arrangementSection.id == sectionId }?.arrangementSection?.name
            ?: return null
        val lower = arrName.trim().lowercase()
        return chart.musicXmlSectionAnchors.firstOrNull {
            it.arrangementSectionName.trim().lowercase() == lower
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    setBackgroundColor(if (darkTheme) Color.BLACK else Color.rgb(247, 247, 247))
                    settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = true
                        @Suppress("DEPRECATION")
                        allowFileAccessFromFileURLs = true
                        mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                    }
                    setOnScrollChangeListener { _, _, scrollY, _, _ ->
                        webScrollY = scrollY
                    }
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            isPageReady = true
                            val scripts = stateHolder.pendingScripts.toList()
                            stateHolder.pendingScripts.clear()
                            for (s in scripts) {
                                view?.evaluateJavascript(s, null)
                            }
                        }
                    }
                    loadDataWithBaseURL(
                        "file:///android_asset/",
                        OSMD_HTML_TEMPLATE,
                        "text/html",
                        "utf-8",
                        null,
                    )
                    webViewRef = this
                }
            },
            update = { wv ->
                wv.setBackgroundColor(if (darkTheme) Color.BLACK else Color.rgb(247, 247, 247))
            },
        )

        if (showAnnotations) {
            InkAnnotationCanvas(
                syncClient = syncClient,
                drawingKey = chartKey,
                legacyFallbackSongId = legacyFallbackSongId,
                isEditing = isEditingInk,
                isEraserMode = isEraserMode,
                penColorArgb = penColorArgb,
                undoNonce = undoNonce,
                clearNonce = clearNonce,
                scrollOffsetY = webScrollY.toFloat(),
                modifier = Modifier.fillMaxSize(),
            )
        }
    }

    LaunchedEffect(chartKey, chart.revisionHash, musicXmlBytes.size, transposeSemitones, darkTheme, zoomScale) {
        val hiddenJson = Json.encodeToString(chart.hiddenPartIds)
        val cutJson = Json.encodeToString(chart.cutMeasures)
        if (stateHolder.loadedChartKey != chartKey || stateHolder.loadedRevisionHash != chart.revisionHash) {
            stateHolder.loadedChartKey = chartKey
            stateHolder.loadedRevisionHash = chart.revisionHash
            stateHolder.lastTranspose = transposeSemitones
            stateHolder.lastDarkTheme = darkTheme
            stateHolder.lastZoomScale = zoomScale
            stateHolder.lastHighlightSig = ""
            val b64 = Base64.encodeToString(musicXmlBytes, Base64.NO_WRAP)
            runJs("window.jellyLoadScore(${jsStringLiteral(b64)}, $transposeSemitones, $darkTheme, $zoomScale, $hiddenJson, $cutJson);")
        } else if (stateHolder.lastTranspose != transposeSemitones ||
            stateHolder.lastDarkTheme != darkTheme ||
            kotlin.math.abs(stateHolder.lastZoomScale - zoomScale) > 0.01
        ) {
            stateHolder.lastTranspose = transposeSemitones
            stateHolder.lastDarkTheme = darkTheme
            stateHolder.lastZoomScale = zoomScale
            runJs("window.jellyUpdateOptions($transposeSemitones, $darkTheme, $zoomScale);")
        }
    }

    LaunchedEffect(activeSectionId, clock.isPlaying, clock.sectionBar, darkTheme, chart.musicXmlSectionAnchors) {
        var sectionStart = 0
        var sectionEnd = 0
        var liveMeasure = 0
        if (activeSectionId != null) {
            resolveAnchor(activeSectionId)?.let { anchor ->
                sectionStart = anchor.startMeasure
                sectionEnd = anchor.endMeasure ?: anchor.startMeasure
                if (clock.isPlaying && clock.sectionBar > 0) {
                    liveMeasure = minOf(sectionEnd, sectionStart + clock.sectionBar - 1)
                }
            }
        }
        val sig = "$sectionStart:$sectionEnd:$liveMeasure:$darkTheme"
        if (stateHolder.lastHighlightSig != sig) {
            stateHolder.lastHighlightSig = sig
            runJs("window.jellyUpdateHighlights($sectionStart, $sectionEnd, $liveMeasure, $darkTheme);")
        }
        if (activeSectionId != null && stateHolder.lastScrolledSectionId != activeSectionId) {
            stateHolder.lastScrolledSectionId = activeSectionId
            if (sectionStart > 0) {
                runJs("window.jellyScrollToMeasure($sectionStart);")
            }
        } else if (activeSectionId == null) {
            stateHolder.lastScrolledSectionId = null
        }
    }

    LaunchedEffect(manualScrollSectionId) {
        val target = manualScrollSectionId ?: return@LaunchedEffect
        resolveAnchor(target)?.let { anchor ->
            runJs("window.jellyScrollToMeasure(${anchor.startMeasure});")
        }
        onClearManualScroll()
    }
}

private fun jsStringLiteral(value: String): String {
    val escaped = value
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
    return "\"$escaped\""
}

private val OSMD_HTML_TEMPLATE = """
<!DOCTYPE html>
<html>
<head>
  <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no">
  <style>
    html, body {
      margin: 0;
      padding: 0;
      background: #000000;
      color: #FFFFFF;
      font-family: sans-serif;
      overflow-x: hidden;
    }
    #stage-wrapper {
      position: relative;
      width: 100%;
    }
    #score-container {
      position: relative;
      width: 100%;
      padding: 12px 10px 64px 10px;
      box-sizing: border-box;
      z-index: 1;
    }
    #highlight-layer {
      position: absolute;
      top: 0;
      left: 0;
      width: 100%;
      height: 100%;
      pointer-events: none;
      z-index: 2;
    }
    .jelly-sec-hl {
      position: absolute;
      border-radius: 4px;
      background: rgba(41, 182, 246, 0.13);
    }
    .jelly-bar-hl {
      position: absolute;
      border-radius: 5px;
      background: rgba(41, 182, 246, 0.24);
      border: 2px solid #29B6F6;
      box-sizing: border-box;
    }
    #status {
      padding: 24px;
      text-align: center;
      color: #888888;
      font-size: 15px;
    }
  </style>
  <script src="opensheetmusicdisplay.min.js"></script>
</head>
<body>
  <div id="status">Loading sheet music…</div>
  <div id="stage-wrapper">
    <div id="score-container"></div>
    <div id="highlight-layer"></div>
  </div>
  <script>
    let osmd = null;
    let currentDark = true;
    let lastHighlight = { start: 0, end: 0, live: 0, dark: true };

    function decodeBase64Utf8(b64) {
      const binary = atob(b64);
      const bytes = new Uint8Array(binary.length);
      for (let i = 0; i < binary.length; i++) {
        bytes[i] = binary.charCodeAt(i);
      }
      return new TextDecoder('utf-8').decode(bytes);
    }

    function applyTheme(dark) {
      currentDark = dark;
      document.documentElement.style.background = dark ? '#000000' : '#f7f7f7';
      document.body.style.background = dark ? '#000000' : '#f7f7f7';
      document.body.style.color = dark ? '#ffffff' : '#111111';
      if (!osmd) return;
      const fg = dark ? '#f4f4f6' : '#111111';
      osmd.setOptions({
        darkMode: dark,
        defaultColorMusic: fg,
        defaultColorLabel: fg,
        defaultColorTitle: fg,
        defaultColorChordName: dark ? '#fcc747' : '#c26105',
        pageBackgroundColor: dark ? '#000000' : '#f7f7f7',
      });
    }

    function renderHighlights() {
      const layer = document.getElementById('highlight-layer');
      const container = document.getElementById('score-container');
      layer.innerHTML = '';
      if (!osmd || !osmd.graphic || !osmd.graphic.MeasureList) return;
      const sStart = lastHighlight.start || 0;
      const sEnd = lastHighlight.end || 0;
      const liveM = lastHighlight.live || 0;
      if (sStart <= 0 && liveM <= 0) return;

      const pxPerUnit = 10.0 * (osmd.zoom || 1.0);
      const style = window.getComputedStyle(container);
      const padLeft = parseFloat(style.paddingLeft) || 0;
      const padTop = parseFloat(style.paddingTop) || 0;
      const list = osmd.graphic.MeasureList;

      for (let i = 0; i < list.length; i++) {
        const staffGroup = list[i];
        if (!staffGroup || !staffGroup[0]) continue;
        let minY = Infinity, maxY = -Infinity, minX = Infinity, maxX = -Infinity;
        let mNum = i + 1;

        for (let s = 0; s < staffGroup.length; s++) {
          const gm = staffGroup[s];
          if (!gm || !gm.PositionAndShape) continue;
          if (s === 0 && typeof gm.MeasureNumber === 'number') {
            mNum = gm.MeasureNumber;
          }
          const pos = gm.PositionAndShape.AbsolutePosition;
          const size = gm.PositionAndShape.Size;
          minX = Math.min(minX, pos.x);
          minY = Math.min(minY, pos.y);
          maxX = Math.max(maxX, pos.x + size.width);
          maxY = Math.max(maxY, pos.y + size.height);
        }
        if (!isFinite(minX) || !isFinite(minY)) continue;

        const inSection = (sStart > 0 && sEnd >= sStart && mNum >= sStart && mNum <= sEnd);
        const isLive = (liveM > 0 && mNum === liveM);
        if (!inSection && !isLive) continue;

        const div = document.createElement('div');
        div.className = isLive ? 'jelly-bar-hl' : 'jelly-sec-hl';
        const leftPx = padLeft + (minX * pxPerUnit) - 2;
        const topPx = padTop + (minY * pxPerUnit) - 4;
        const widthPx = Math.max(12, (maxX - minX) * pxPerUnit + 4);
        const heightPx = Math.max(24, (maxY - minY) * pxPerUnit + 8);
        div.style.left = leftPx + 'px';
        div.style.top = topPx + 'px';
        div.style.width = widthPx + 'px';
        div.style.height = heightPx + 'px';
        layer.appendChild(div);

        if (isLive) {
          const viewTop = window.scrollY;
          const viewBottom = viewTop + window.innerHeight;
          if (topPx < viewTop + 20 || (topPx + heightPx) > viewBottom - 40) {
            window.scrollTo({ top: Math.max(0, topPx - 36), behavior: 'smooth' });
          }
        }
      }
    }

    async function windowLoadInternal(b64, transpose, dark, zoom, hiddenParts, cutMeasures) {
      const statusEl = document.getElementById('status');
      const container = document.getElementById('score-container');
      try {
        if (typeof opensheetmusicdisplay === 'undefined') {
          statusEl.textContent = 'Sheet music engine unavailable.';
          return;
        }
        statusEl.style.display = 'block';
        statusEl.textContent = 'Rendering sheet music…';
        container.innerHTML = '';
        document.getElementById('highlight-layer').innerHTML = '';

        osmd = new opensheetmusicdisplay.OpenSheetMusicDisplay(container, {
          autoResize: true,
          backend: 'svg',
          drawingParameters: 'compacttight',
          drawTitle: true,
          drawSubtitle: true,
          drawComposer: false,
          drawPartNames: true,
          drawMeasureNumbers: true,
          drawCredits: false,
          followCursor: false,
        });
        if (opensheetmusicdisplay.TransposeCalculator) {
          osmd.TransposeCalculator = new opensheetmusicdisplay.TransposeCalculator();
        }
        applyTheme(dark);

        const xmlText = decodeBase64Utf8(b64);
        await osmd.load(xmlText);

        if (osmd.Sheet) {
          osmd.Sheet.Transpose = transpose || 0;
          if (Array.isArray(hiddenParts) && hiddenParts.length > 0 && Array.isArray(osmd.Sheet.Parts)) {
            for (const p of osmd.Sheet.Parts) {
              if (hiddenParts.includes(p.IdString)) {
                p.Visible = false;
              }
            }
          }
        }
        osmd.zoom = zoom || 1.0;
        osmd.updateGraphic();
        osmd.render();
        statusEl.style.display = 'none';
        renderHighlights();
      } catch (e) {
        statusEl.style.display = 'block';
        statusEl.textContent = 'Could not render MusicXML: ' + (e && e.message ? e.message : e);
      }
    }

    window.jellyLoadScore = function(b64, transpose, dark, zoom, hiddenParts, cutMeasures) {
      windowLoadInternal(b64, transpose, dark, zoom, hiddenParts || [], cutMeasures || []);
    };

    window.jellyUpdateOptions = function(transpose, dark, zoom) {
      if (!osmd) return;
      try {
        applyTheme(dark);
        if (osmd.Sheet) {
          osmd.Sheet.Transpose = transpose || 0;
        }
        osmd.zoom = zoom || 1.0;
        osmd.updateGraphic();
        osmd.render();
        renderHighlights();
      } catch (e) {}
    };

    window.jellyUpdateHighlights = function(sectionStart, sectionEnd, liveMeasure, dark) {
      lastHighlight = { start: sectionStart || 0, end: sectionEnd || 0, live: liveMeasure || 0, dark: !!dark };
      renderHighlights();
    };

    window.jellyScrollToMeasure = function(measureNumber) {
      if (!osmd || !osmd.graphic || !osmd.graphic.MeasureList) return;
      const targetIdx = Math.max(0, measureNumber - 1);
      const list = osmd.graphic.MeasureList;
      let row = null;
      for (let i = 0; i < list.length; i++) {
        const staffGroup = list[i];
        if (!staffGroup || !staffGroup[0]) continue;
        const m = staffGroup[0];
        if (m.MeasureNumber === measureNumber || i === targetIdx) {
          row = m;
          if (m.MeasureNumber === measureNumber) break;
        }
      }
      if (!row || !row.PositionAndShape) return;
      const yUnits = row.PositionAndShape.AbsolutePosition.y;
      const pxPerUnit = 10.0 * (osmd.zoom || 1.0);
      const targetY = Math.max(0, (yUnits * pxPerUnit) - 28);
      window.scrollTo({ top: targetY, behavior: 'smooth' });
    };
  </script>
</body>
</html>
""".trimIndent()
