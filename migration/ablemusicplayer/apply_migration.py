#!/usr/bin/env python3
from __future__ import annotations
import argparse
import shutil
import re
from pathlib import Path


def replace_once(text: str, old: str, new: str, label: str) -> str:
    if new in text:
        return text
    if old not in text:
        raise SystemExit(f"Migration stopped: expected {label} anchor was not found")
    return text.replace(old, new, 1)


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--source-root", required=True, type=Path)
    parser.add_argument("--resolver-source", required=True, type=Path)
    parser.add_argument("--notice-source", required=True, type=Path)
    args = parser.parse_args()
    root = args.source_root.resolve()
    app = root / "app"
    if not (app / "build.gradle.kts").is_file() or not (root / "settings.gradle.kts").is_file():
        raise SystemExit("Migration stopped: VYORA Gradle project root was not found")

    settings_file = root / "settings.gradle.kts"
    settings = replace_once(
        settings_file.read_text(encoding="utf-8"),
        "    mavenCentral()\n  }\n}\n\nrootProject.name",
        '    mavenCentral()\n    maven("https://jitpack.io") {\n      content { includeGroup("com.github.TeamNewPipe") }\n    }\n  }\n}\n\nrootProject.name',
        "dependency repository block",
    )
    settings_file.write_text(settings, encoding="utf-8")

    catalog_file = root / "gradle/libs.versions.toml"
    if not catalog_file.is_file():
        raise SystemExit("Migration stopped: gradle/libs.versions.toml is missing")
    catalog = catalog_file.read_text(encoding="utf-8")
    if "newpipeExtractor =" not in catalog:
        catalog = replace_once(catalog, 'media3 = "1.5.1"', 'media3 = "1.5.1"\nnewpipeExtractor = "v0.27.1"', "version catalog versions")
    if "newpipe-extractor =" not in catalog:
        catalog = replace_once(
            catalog,
            'okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }',
            'okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }\nnewpipe-extractor = { group = "com.github.TeamNewPipe", name = "NewPipeExtractor", version.ref = "newpipeExtractor" }',
            "version catalog library aliases",
        )
    catalog_file.write_text(catalog, encoding="utf-8")

    gradle_file = app / "build.gradle.kts"
    gradle = replace_once(
        gradle_file.read_text(encoding="utf-8"),
        "  implementation(libs.okhttp)\n",
        "  implementation(libs.okhttp)\n  // AbleMusicPlayer-style extraction via NewPipeExtractor.\n  implementation(libs.newpipe.extractor)\n",
        "app dependency list",
    )
    if "coreLibraryDesugaring(" not in gradle:
        gradle = replace_once(
            gradle,
            "  implementation(libs.newpipe.extractor)\n",
            "  implementation(libs.newpipe.extractor)\n  coreLibraryDesugaring(\\"com.android.tools:desugar_jdk_libs:2.1.5\\")\n",
            "core library desugaring dependency",
        )
    if "isCoreLibraryDesugaringEnabled = true" not in gradle:
        android_match = re.search(r"android\\s*\\{", gradle)
        if not android_match:
            raise SystemExit("Migration stopped: android Gradle block was not found")
        compile_match = re.search(r"compileOptions\\s*\\{", gradle[android_match.end():])
        if compile_match:
            insert_at = android_match.end() + compile_match.end()
            gradle = gradle[:insert_at] + "\\n        isCoreLibraryDesugaringEnabled = true" + gradle[insert_at:]
        else:
            insert_at = android_match.end()
            gradle = gradle[:insert_at] + "\\n    compileOptions {\\n        isCoreLibraryDesugaringEnabled = true\\n    }" + gradle[insert_at:]
    gradle_file.write_text(gradle, encoding="utf-8")

    package = app / "src/main/java/com/vyorasound/app"
    repo_file = package / "repository/InnerTubeMusicRepository.kt"
    repo = repo_file.read_text(encoding="utf-8")
    repo = replace_once(
        repo,
        "import kotlinx.coroutines.Dispatchers",
        "import kotlinx.coroutines.CancellationException\nimport kotlinx.coroutines.Dispatchers",
        "coroutine imports",
    )
    repo = replace_once(
        repo,
        "    private val authProvider: YouTubeAuthProvider = NoOpYouTubeAuthProvider\n) : MusicRepository {",
        "    private val authProvider: YouTubeAuthProvider = NoOpYouTubeAuthProvider,\n    private val ableStyleStreamResolver: AbleStyleStreamResolver = AbleStyleStreamResolver()\n) : MusicRepository {",
        "repository resolver constructor",
    )
    repo = replace_once(
        repo,
        "            ensureVisitorData()\n            ensureNativeVisitorData()",
        """            val ableStyleStream = try {
                ableStyleStreamResolver.resolve(videoId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                PlaybackDiagnostics.w(
                    "AbleStyleResolveFailed | videoId=$videoId | reason=${error.message ?: error.javaClass.simpleName}"
                )
                null
            }
            if (ableStyleStream != null) {
                val probe = streamProber.probe(ableStyleStream)
                if (probe.isPlayable) {
                    streamCache.put(videoId, ableStyleStream)
                    PlaybackDiagnostics.i(
                        "AbleStyleStreamCached | videoId=$videoId | itag=${ableStyleStream.itag} | bitrate=${ableStyleStream.bitrate}"
                    )
                    return@withContext Result.success(ableStyleStream)
                }
                PlaybackDiagnostics.w(
                    "AbleStyleStreamRejected | videoId=$videoId | status=${probe.httpStatus} | reason=${probe.errorDetail}"
                )
            }
            // Preserve the existing InnerTube player-resolution path as fallback.
            ensureVisitorData()
            ensureNativeVisitorData()""",
        "playback resolver insertion point",
    )
    repo_file.write_text(repo, encoding="utf-8")

    resolver_dest = package / "repository/AbleStyleStreamResolver.kt"
    resolver_dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(args.resolver_source, resolver_dest)
    shutil.copy2(args.notice_source, root / "THIRD_PARTY_NOTICES.md")

    if "AbleStyleStreamResolver" not in repo_file.read_text(encoding="utf-8"):
        raise SystemExit("Migration stopped: repository resolver wiring is missing")
    print("NewPipeExtractor is primary; the existing InnerTube Player resolver remains the fallback.")


if __name__ == "__main__":
    main()
