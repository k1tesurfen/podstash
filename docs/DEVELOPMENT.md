# Development setup

Everything runs from the command line. Android Studio is optional.

## One-time setup (macOS)

```sh
brew install --cask android-commandlinetools android-platform-tools
brew install openjdk@21
export JAVA_HOME=/opt/homebrew/opt/openjdk@21          # Gradle needs a JDK 21 (Robolectric needs it for SDK 36+)
export ANDROID_HOME=/opt/homebrew/share/android-commandlinetools
echo "sdk.dir=$ANDROID_HOME" > local.properties        # gitignored
sdkmanager --sdk_root=$ANDROID_HOME "platforms;android-37.2" "build-tools;37.0.0" "platform-tools" \
  "emulator" "system-images;android-37.0;google_apis;arm64-v8a"
```

## Everyday commands

| What | Command |
|---|---|
| Build and install on the connected phone/emulator | `./gradlew :app:installDebug` |
| Everything CI runs | `./gradlew checkNoMaterial ktlintCheck detekt testDebugUnitTest :core:model:test verifyRoborazziDebug lintDebug assembleDebug` |
| Auto-format Kotlin | `./gradlew ktlintFormat` |
| Re-record screenshots after an intended visual change | `./gradlew recordRoborazziDebug` |
| Compare screenshots (writes diffs to `build/outputs/roborazzi`) | `./gradlew verifyRoborazziDebug` (or `compareRoborazziDebug`) |

## Devices

- **Phone:** Nothing Phone 3 over adb Wireless Debugging (`adb pair`, then `adb connect`).
- **Emulator** (headless): `avdmanager create avd -n podstash_api37 -k "system-images;android-37.0;google_apis;arm64-v8a" -d pixel_9`,
  then `emulator -avd podstash_api37 -no-window -no-audio -no-boot-anim -gpu swiftshader_indirect &`.

## Modules

See `docs/ARCHITECTURE.md` §5. Build conventions live in `build-logic/convention`:

| Plugin | Does |
|---|---|
| `podstash.android.application` / `.android.library` / `.jvm.library` | SDK levels, Java/Kotlin target, lint, ktlint, detekt, no-Material guard |
| `podstash.android.compose` | Compose compiler + foundation/ui/animation (never Material) |
| `podstash.hilt`, `podstash.room`, `podstash.roborazzi` | KSP + Hilt, Room with schema export, screenshot tests |

The **no-Material guard** (`checkNoMaterial`) runs before every build of every module and fails if any
`androidx.compose.material*` artifact ends up on any classpath, even transitively.

## Releasing (M6)

Push a tag `vX.Y.Z` → `.github/workflows/release.yml` builds a signed `.aab` and uploads it to the Play
**internal testing** track with Gradle Play Publisher. Version code = GitHub run number, version name = tag.

GitHub Actions secrets (never committed):

| Secret | Content |
|---|---|
| `UPLOAD_KEYSTORE_BASE64` | upload keystore, `base64 -i upload.jks` |
| `UPLOAD_STORE_PASSWORD`, `UPLOAD_KEY_ALIAS`, `UPLOAD_KEY_PASSWORD` | keystore credentials |
| `PLAY_SERVICE_ACCOUNT_JSON` | JSON key of the Play Console service account |

The very first upload must be done by hand in Play Console (Play requires it before the API can publish).
