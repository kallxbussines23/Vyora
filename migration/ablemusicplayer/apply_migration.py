#!/usr/bin/env python3
from __future__ import annotations
import argparse
import shutil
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
        "  implementation(libs.okhttp)\n  // AbleMusicPlayer-style extraction through NewPipeExtractor.\n  implementation(libs.newpipe.extractor)\n",
        "app dependency list",
    )
    gradle_file.write_text(gradle, encoding="utf-8")

    package = app / "src/main/java/com/vyorasound/app"
    application_file = package / "VyoraApplication.kt"
    application = replace_once(
        application_file.read_text(encoding="utf-8"),
        "import com.vyorasound.app.repository.YtDlpStreamResolver",
        "import com.vyorasound.app.repository.AbleStyleStreamResolver",
        "application resolver import",
    )
    application = replace_once(
        application,
        "val ytDlpStreamResolver: YtDlpStreamResolver by lazy {\n        YtDlpStreamResolver(application.applicationContext)\n    }",
        "val ytDlpStreamResolver: AbleStyleStreamResolver by lazy {\n        AbleStyleStreamResolver(application.applicationContext)\n    }",
        "application resolver wiring",
    )
    application_file.write_text(application, encoding="utf-8")

    resolver_dest = package / "repository/AbleStyleStreamResolver.kt"
    resolver_dest.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(args.resolver_source, resolver_dest)
    shutil.copy2(args.notice_source, root / "THIRD_PARTY_NOTICES.md")

    resolver_text = resolver_dest.read_text(encoding="utf-8")
    if "NewPipeAudioStreamResolver" not in resolver_text or "YtDlpStreamResolver(context)" not in resolver_text:
        raise SystemExit("Migration stopped: NewPipe primary / yt-dlp fallback wiring is incomplete")
    print("AbleMusicPlayer-style NewPipeExtractor resolver installed as primary; yt-dlp retained as fallback.")


if __name__ == "__main__":
    main()
