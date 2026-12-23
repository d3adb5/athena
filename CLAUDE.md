# CLAUDE.md

Athena: an Android game streaming client for Ares, Apollo and Sunshine, a fork of Artemis (Moonlight) for Android
handhelds. Features, ports and protocols: README.md (keep it current). Open work is tracked outside this repository.
The repository is public: no device ids, host names, addresses, home paths or personal details in code, docs or
commit messages.

## Build and test

- JDK 21, Android SDK with NDK 27.0.12077973. `sdk.dir` (and optional `signing.*`) go in `local.properties`
  (untracked). Never commit or print keys.
- A new clone or worktree: `git submodule update --init --recursive`. Java work alone needs only
  `libs/retroid-client`.
- Unit tests: `./gradlew testDebugUnitTest`. Without the native submodules (or Rust and Meson) add
  `-x buildWebrtcApm -x buildDeepFilter`. Coverage: `./gradlew createDebugUnitTestCoverageReport`.
- APK: `./gradlew assembleRelease` → `app/build/outputs/apk/release/` (arm64-v8a only; unsigned without `signing.*`).
  DeepFilterNet needs Rust with `aarch64-linux-android` and cargo-ndk.
- CI: `.github/workflows/android.yml`. A push to `master` with a `fix:`, `feat:` or breaking commit since the last
  tag publishes a signed release, so pick commit subjects accordingly.

## Unit tests

- JUnit and Robolectric in `app/src/test/java/com/limelight`; there are no instrumented tests.
- Robolectric tests use `@Config(sdk = {33})` (the mDNS one 34 and 36). Shadows in
  `app/src/test/java/com/limelight/shadows`:
  `ShadowMoonBridge` (needed by anything that would load the native library, e.g. `PreferenceConfiguration` or
  `ShortcutTrampoline`), `ShadowGameManager`, `ShadowBackdropFrameRenderer`.
- Goldens (what Athena sends to Retroid Tools): `app/src/test/resources/golden`; `GOLDEN_UPDATE=1` rewrites them.
  Review the diff: it is the wire changing.
- `app/src/test/resources/com/limelight/stream/lifecycle-table.txt` pins every stream life cycle transition for both
  adapters (`LifecycleGame`, `LegacyGame`); each run writes what it got to `app/build/lifecycle-table.*.txt`.

## Upstream

- Remotes: `upstream` = ClassicOldSong/moonlight-android, `hestia` = MrOz59/hestia-android. Keep merges and
  cherry-picks easy: new code in its own files, the smallest hook in upstream files, no renames or reformatting.
- Never take upstream's later frame pacing rework (README.md, top).
- LF line endings (`.gitattributes`).

## Where our code lives

All under `app/src/main/java/com/limelight` unless a path says otherwise.

- Stream life cycle: read `stream/StreamLifecycle.java` before touching `Game.java`'s callbacks. It takes events and
  emits effects, which `Game` applies. `stream/StreamRegistry.java` is what code outside `Game` may ask of a stream;
  `stream/LaunchCurtain.java` is the launch screen.
- `StreamSessionService.java` (background session), `suspend/` (screen off), `sessions/` (session announcements).
- `hestia/` (Ares API; `hestia/AresHost.java` gates what only an Ares host gets).
- `mic/` (actions for Retroid Tools), `fallback/` (local play), `preferences/` (settings, host ports).
- `utils/`: Cocoon integration, running-game reminder, Steam library shortcuts.
- `binding/video/` decoder (`DecoderChoice.java` keeps the chosen codecs).
- Retroid Tools protocols: the `libs/retroid-client` submodule, compiled as app sources. Every integration must keep
  working when the other side is stock or absent.
- Native: `app/src/main/jni/moonlight-core/moonlight-common-c` (our fork d3adb5/athena-core, branch `athena`),
  `app/src/main/webrtc-apm`, `app/src/main/deepfilter`.

## Decided

- Screen-off suspend and the Ares stream pause are built and in use; see README.md.
- "Decoder speed" stays at Maximum by default: a slower decoder saved nothing measurable.

## Device rules

- Unit tests first; on a device, only a short check of each changed path.
- Don't replace an installed release build or clear its data without asking.
- Athena deletes `.art` files it keeps in the Steam library shortcuts folder; back up a launcher's data before tests
  that touch that folder or setting.
- Afterwards restore changed settings and leave nothing of yours running or installed.
