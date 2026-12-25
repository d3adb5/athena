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
- `hestia/` (Ares API; `hestia/AresHost.java` gates what only an Ares host gets; `hestia/StreamProtocol.java` =
  the stream protocol's semantic version, bumped with every wire change together with Ares and retroid-client's
  CONTRACTS.md, never sent in session/prepare, whose keys Ares checks exactly).
- `menu/` (the menu over the stream: `MenuNavigator` = pages, focus, question, tested; `StreamMenu` draws it;
  `MenuLook` = fixed sizes and drawables); `GameMenu.java` fills it.
- `look/` (Settings > Look and following Retroid Tools' Quick Panel: `Look` = every colour, corner and time resolved,
  pure and tested, `LookTest` pins the built-in one; `LookRow` = the settings' values; `Looks` = the one in force and
  when Retroid Tools is asked; `DialogLook.paint` right after a dialog's show(); `preferences/LookSetting` = the page).
  A new view takes its colours from `Looks.now()`, a new dialog gets the paint call.
- `lists/` (the host and game lists: `ListScreen` = hint line, X's sheet of the tile's context menu, Start, the slide;
  the tiles draw their own focus) and `preferences/SettingsPanes.java` (the settings in two panes: `SettingsRows` = one
  category's rows, `SettingValue` = what a row shows; a profile's editor keeps the one list); `ui/HintLine.java`.
- `ui/`: `LaunchScreen` (ShortcutTrampoline's black screen, then Game's launch screen), `StreamNotice` (every in-stream
  message, as Retroid Tools' pill in the stream's own view tree), `ConnectionWarning` (shrinks to its icon).
- `mic/` (actions for Retroid Tools), `fallback/` (local play), `preferences/` (settings, host ports).
- `utils/`: Cocoon integration, running-game reminder, Steam library shortcuts.
- `binding/video/` decoder (`DecoderChoice.java` keeps the chosen codecs).
- Retroid Tools protocols: the `libs/retroid-client` submodule, compiled as app sources. Every integration must keep
  working when the other side is stock or absent.
- Native: `app/src/main/jni/moonlight-core/moonlight-common-c` (our fork d3adb5/athena-core, branch `athena`),
  `app/src/main/webrtc-apm`, `app/src/main/deepfilter`.

## Names that differ from the screen

- The UI says Ares (d3adb5/ares; server_name Ares or Hermes accepted, wire unchanged).
- Option "Request isolated session" = pref checkbox_use_virtual_display, wire virtualDisplay=1 (names kept).
- Icon: store-assets/athena-icon.svg, scripts/render-athena-icon.sh.

## How the stream works

- **Life cycle**: stream/StreamLifecycle (states, effects run by Game.apply(); test resource
  com/limelight/stream/lifecycle-table.txt pins every transition, LifecycleGame vs LegacyGame = Game of 8d19d962f).
  stream/StreamRegistry = what code outside Game asks of the stream (main thread); utils/Cocoon (its packages, Athena's
  intents), utils/Tasks (own tasks); preferences/*Setting out of StreamSettings, MicPreview (mic only while its row
  shows).
- **Background session** (setting checkbox_background_session, default on): Game is no longer noHistory; onStop keeps a
  connected stream (StreamLifecycle.canKeepInBackground: not finishing, PiP or screen off), decoder park()/unpark()
  (restart on the new surface via codec recovery, IDR), game audio muted, mic off, StreamSessionService (FGS
  connectedDevice, connect to stopConnection, notification with Disconnect); Cocoon's root helper sees the live task and
  offers Resume; relaunching the same game resumes, another ends it first (onNewIntent).
- **Recents**: Game is excludeFromRecents and Android trims an excluded task behind Home once another app opens
  (recent-task-trimmed): when Game roots its task, a connected stream clears the flag (AppTask.setExcludeFromRecents),
  finish() sets it.
- **Same stream**: StreamIdentity (app UUIDs when both have one; .art launches have id -1). Resume answered 503 (Ares
  dropped a client that died silently) launches instead (NvConnection.resumeApp).
- **Notification**: `NotificationAsk`: POST_NOTIFICATIONS asked once at the first background-session stream (or turning
  the setting on); a grant re-posts the notification.
- **Screen off**: suspend = disconnect without quit (state SUSPENDED; a stream suspended behind another app stays
  through further screen-offs), task + StreamSessionService kept ("Suspended", Continue/Disconnect), Wi-Fi locks
  released; record suspend/SuspendedStream (prefs suspended_stream, boot count); onResume → recreate() → curtain waits
  for a network (suspend/NetworkWait, no limit, B leaves) → resume only (NvConnection.setResumeOnly,
  suspend/ResumeCheck: never launches or quits). No game left to resume: the launch screen asks
  (suspend/StartQuestion: Close, or "Start it" when nothing else runs on the host); suspend/OldCard: a card from recents
  only resumes. Setting checkbox_suspend_at_screen_off (default on, needs background session); old behaviour in PiP,
  external display, SDK ≥ 35. Ares keeps the game; the Ares pause message (built: Ares `stream_pause.h`, SDP
  `x-ares-general.streamPause`, `Game.pauseHost()`) serves the screen-on background case; Wi-Fi may rest meanwhile
  (stream/WifiLocks, setting "Let Wi-Fi rest while paused").
- **Running-game reminder**: utils/RunningGameReminder: "<game> is still running" (Continue / Quit and start / Cancel);
  Continue from ShortcutTrampoline goes through Cocoon Imago (utils/CocoonLaunch, its patch "Launch a game for another
  app": net.d3adb5.cocoon.action.LAUNCH_GAME, signature-guarded), else resumes directly. Switching games from Cocoon:
  pure stream/GameSwitch, capability switch-game:1, extra net.d3adb5.cocoon.extra.KEPT (README.md).
- **Launch screen** (quiet launch from a shortcut): lifts when Ares says the picture is shown (control message 0x7A01,
  athena-core LiGetHostStreamCurtain, asked per frame; pure stream/LaunchCurtain: host limit + 3 s if the word is lost,
  the old 6 kB frame guess only for hosts without the message). Ares side: its notes isolated-sessions/steam-library.md
  "The curtain per frame" (`steam-library-hide-steam-timeout`, default 7 s).
- **Local fallback** (fd2c619e, ac7996df): ShortcutTrampoline, host offline only (never a host that answers), pref
  list_local_fallback (off default = as before; only installed emulators listed). Home = SSID equals pref
  local_fallback_home_wifi (needs ACCESS_FINE_LOCATION + location on; empty = never): there as before; elsewhere (Wi-Fi
  on but unconnected: wait 20 s) a 5 s countdown to `LAUNCH_GAME` (com.droiddeck.launcher / app.gamenative, extras
  app_id int, game_source STEAM) for .art [steamappid] in local_fallback_games, else "isn't installed locally";
  unreadable SSID = ask only. Pure fallback/LocalFallback; setprop debug.athena.fallback_net home|away.
- **Steam library shortcuts** (3f46c8fd): Ares apps.json "steam-library" installed|all on its Steam entry lists the
  games (`<SteamAppId>`, stable UUID, cmd + steam://rungameid); Athena Settings > Host settings > Steam library
  shortcuts folder keeps one .art per game there ([steamappid] first for Cocoon's art) and hides them from its grid;
  refreshed as a stream starts and 3 s/15 s after it ends (Ares reloads its library only while no session streams; warm
  ones don't count). Cocoon has no Athena player: import /sdcard/Download/athena-cocoon-platform.json (Daijisho format,
  platform athena = ROMs/athena).
- **A stream from adb**: `am start -n local.retroid.athena/com.limelight.ShortcutTrampoline -a
  android.intent.action.VIEW -d file:///sdcard/ROMs/athena/<name>.art`.

## Video

- **Frame pacing**: "keep", the default (keep every frame at low latency); bench and results in Ares: tools/latency,
  docs/latency-measurements.md.
- **HDR**: sends the panel's luminance in clientHdrCapDisplayData (Display.HdrCapabilities; settings "HDR peak/average
  brightness, black level" override it, empty = Android's; RP6 reports 420 nits for a 550-nit panel); Ares passes it to
  Gamescope. Codec restarts (HDR metadata) need no choreographer quiesce with frame pacing "keep" (a5d13ba7).
- **Decoder speed** (list_decoder_speed: 0 max, else x frame rate); KeepPacer (pure, tested) holds keep's arithmetic;
  overlay/log "Decoder accepted: try N: keys".

## Microphone and input

- Mic on/off (538bc076f): the game menu's Microphone switch and Retroid Tools' action "mic" (mic/MicActionsService,
  MicSetting: sets checkbox_enable_microphone and an active profile's, live in a stream via MicSetting.Listener,
  broadcasts ATHENA_MIC); with RECORD_AUDIO granted streams negotiate the mic channel even while off.
- Retroid Tools v3 actions (MicActionsService on retroid-client's ShortcutActionsService, Retroid Tools' uid only): mic
  (toggle), mic.echo, mic.noise, mic.device (choices), mic.boost (range 0-36 dB), stream.disconnect (enabled while
  connected); capture settings restart a streaming capture (Game.applyCaptureSettings, MicSetting.CaptureListener),
  boost changes live, host connection untouched.
- Exported `local.retroid.athena.action.MICROPHONE_SETTINGS` (alias .MicrophoneSettings).
- Mic noise suppression Off/Standard/DeepFilterNet3 (app/src/main/deepfilter: submodule v0.5.6 + Rust JNI bridge,
  cargo-ndk, arm64 only, APK ~21 MB total; runs after AEC; Mumla's defaults 100 dB/0/-15/35/35; logs show 6-9 ms per 20
  ms read, 30 ms delay).
- Back paddles (core Paddles): xpad HAPPY5-8 = PADDLE1,3,2,4. M1/M2 of the built-in pad send nothing: M1/M2 as PADDLE2/1
  is shelved on branch m1-m2-paddles with Ares' virtual Switch 2 Pro (Ares branch switch2-pro, libvirtualhid
  feat/switch2-pro on d3adb5, no PR), 2026-12-11: Steam holds a libusb pad's exclusive claim, so games with Steam Input
  off get nothing, and making Steam ignore the pad globally was rejected. Don't retry unless SDL reads Switch 2 pads
  over hidraw (Ares' CLAUDE.md, "Shelved or dropped").

## Decided

- Screen-off suspend and the Ares stream pause are built and in use; see README.md.
- "Decoder speed" stays at Maximum by default: a slower decoder saved nothing measurable.

## Device rules

- Unit tests first; on a device, only a short check of each changed path.
- Don't replace an installed release build or clear its data without asking.
- Athena deletes `.art` files it keeps in the Steam library shortcuts folder; back up a launcher's data before tests
  that touch that folder or setting.
- Afterwards restore changed settings and leave nothing of yours running or installed.
