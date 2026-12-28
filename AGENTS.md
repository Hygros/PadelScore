# Padel Score repository notes

## Product boundaries
- `:app` is the standalone Wear OS app. Scoring and local history must remain usable without a phone.
- `:mobile` is optional and only handles watch sync, statistics viewing, and Health Connect import.
- Do not add backend services, accounts, analytics, crash reporting, direct network features, location access, new permissions, or expanded companion scope without prior discussion.

## Architecture
- Scoring and serving rules: `app/src/main/java/ch/hygro/padelscore/logic`
- Persistence, history, codecs: `app/src/main/java/ch/hygro/padelscore/storage`
- Wear UI: `app/src/main/java/ch/hygro/padelscore/presentation`
- Sync protocol changes must preserve revision handling, watch-generation IDs, stale-message protection, and durable workout/deletion processing.

## Documentation, README and GitHub Pages
- `README.md`, `docs/index.html` and `docs/privacy-policy.md` are user-facing documentation and must be updated together when features, UI, install/Play instructions, privacy/data handling, or screenshots change.
- GitHub Pages serves the static `docs/` directory (`.nojekyll`, no Jekyll build). `.github/workflows/pages.yml` deploys it on pushes to `main` touching `docs/**` or the workflow; a README-only commit does not redeploy Pages. If the website should reflect a change, include the `docs/` update in the same change.
- Keep feature lists, install/Play links, privacy claims and support details aligned between `README.md`, `docs/index.html` and `docs/privacy-policy.md`.
- README images use `docs/screenshots/<name>.png`; the website uses the same files as `screenshots/<name>.png` relative to `docs/`. Keep `og:image`, favicon, header/footer and gallery references pointing to existing files, and update README and the website together when adding, replacing or renaming a screenshot.
- Recapture every affected screenshot from the current debug build rather than leaving older screens behind. Check all README/website sections, including pause, point correction, player names, companion app and all four match-statistics screenshots (`stats-01` to `stats-04`).
- Follow existing image conventions: watch screenshots are 454×454 RGBA PNGs with the circular alpha mask; companion screenshots are 1080×2400 PNGs. `docs/screenshots/PlayStore/` holds store-listing assets separately and is not referenced directly by README or the website.
- Before finishing documentation or UI work, verify that every referenced image exists, no stale screenshots remain in the edited sections, and README and GitHub Pages describe the current app behavior.

## Toolchain
- Run Gradle with Java 25.
- Java source/target compatibility stays at 11 unless intentionally changing platform requirements.
- Android modules target API 37. Wear minSdk 30, mobile minSdk 28.
- Repositories are controlled in `settings.gradle.kts` (`RepositoriesMode.FAIL_ON_PROJECT_REPOS`).

## Verification
- Single test class: `.\gradlew.bat :app:testDebugUnitTest --tests "fully.qualified.TestClass"`
- Full JVM tests: `.\gradlew.bat :app:testDebugUnitTest :mobile:testDebugUnitTest`
- Fast compile check: `.\gradlew.bat :app:assembleDebug :mobile:assembleDebug`
- CI release validation:
  - `.\gradlew.bat :app:lintRelease :mobile:lintRelease`
  - `.\gradlew.bat :app:bundleRelease :mobile:bundleRelease`
- Scoring or serving changes require focused unit tests.
- UI, persistence, lifecycle, gesture, fitness, or ambient-mode changes may require Wear OS emulator validation.

## Privacy and release constraints
- Treat the absence of app-declared `INTERNET` permission as a product requirement. After dependency or manifest changes run:
  - `.\gradlew.bat :app:processReleaseMainManifest :mobile:processReleaseMainManifest`
- Current Play build is not F-Droid compatible. Do not describe it as such.
- Do not update dependencies without a compatibility, security, consistency, or release reason.
- Release signing uses only:
  - `PADELSCORE_UPLOAD_STORE_FILE`
  - `PADELSCORE_UPLOAD_STORE_PASSWORD`
  - `PADELSCORE_UPLOAD_KEY_ALIAS`
  - `PADELSCORE_UPLOAD_KEY_PASSWORD`

## Never commit
- `build/` outputs, APKs, AABs, mappings, audit files
- `local.properties`
- keystores, signing material, credentials, tokens
- device identifiers, health records, purchase tokens
