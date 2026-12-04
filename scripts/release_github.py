#!/usr/bin/env python3
"""
One-command signed Release APK build + GitHub Release publisher for JellyAndroid.
"""

from __future__ import annotations

import argparse
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
BUILD_GRADLE = REPO_ROOT / "app" / "build.gradle.kts"
RELEASE_APK = REPO_ROOT / "app" / "build" / "outputs" / "apk" / "release" / "app-release.apk"
GITHUB_REPO = "rghapro/JellyAndroid"


def read_versions() -> tuple[int, str]:
    text = BUILD_GRADLE.read_text(encoding="utf-8")
    m_code = re.search(r"versionCode\s*=\s*(\d+)", text)
    m_name = re.search(r'versionName\s*=\s*"([^"]+)"', text)
    if not m_code or not m_name:
        raise RuntimeError(f"Could not parse versionCode/versionName in {BUILD_GRADLE}")
    return int(m_code.group(1)), m_name.group(1)


def write_versions(version_code: int, version_name: str) -> None:
    text = BUILD_GRADLE.read_text(encoding="utf-8")
    text = re.sub(r"versionCode\s*=\s*\d+", f"versionCode = {version_code}", text, count=1)
    text = re.sub(r'versionName\s*=\s*"[^"]+"', f'versionName = "{version_name}"', text, count=1)
    BUILD_GRADLE.write_text(text, encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser(description="Build signed JellyAndroid APK and publish to GitHub Releases.")
    parser.add_argument("--version", help="Optional versionName override (e.g. 1.0.1).")
    parser.add_argument("--no-bump", action="store_true", help="Do not increment versionCode.")
    parser.add_argument("--tag", help="Optional release tag override (default: v<versionName> or v<versionName>-b<versionCode>).")
    parser.add_argument("--notes", default="", help="Release changelog notes.")
    args = parser.parse_args()

    version_code, version_name = read_versions()
    if not args.no_bump:
        version_code += 1
    if args.version:
        version_name = args.version.strip().lstrip("vV")

    if not args.no_bump or args.version:
        write_versions(version_code, version_name)
        print(f"Updated Gradle version: v{version_name} (versionCode={version_code})")
    else:
        print(f"Using current Gradle version: v{version_name} (versionCode={version_code})")

    tag = args.tag or (f"v{version_name}" if version_code == 1 else f"v{version_name}-b{version_code}")
    notes = args.notes.strip() or f"Jelly Android {tag} (build {version_code})"

    print("Running unit tests & assembleRelease...")
    subprocess.run(
        ["./gradlew", "testDebugUnitTest", "assembleRelease"],
        cwd=str(REPO_ROOT),
        check=True,
    )
    if not RELEASE_APK.exists():
        raise RuntimeError(f"Expected release APK not found at {RELEASE_APK}")

    with tempfile.TemporaryDirectory(prefix="jelly_android_rel_") as tmpdir:
        staged_apk = Path(tmpdir) / f"JellyAndroid-{tag}.apk"
        shutil.copy2(RELEASE_APK, staged_apk)
        print(f"Publishing GitHub Release {tag} ({staged_apk.name})...")
        subprocess.run(
            [
                "gh",
                "release",
                "create",
                tag,
                str(staged_apk),
                "--repo",
                GITHUB_REPO,
                "--title",
                f"Jelly Android {tag}",
                "--notes",
                notes,
            ],
            cwd=str(REPO_ROOT),
            check=True,
        )

    print(f"Done! Release {tag} is live on GitHub.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
