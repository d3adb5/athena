# Athena

Athena is an Android client for [Ares](https://github.com/d3adb5/ares) (a fork of
[Hermes](https://github.com/MrOz59/hermes), which it also works with), Apollo and Sunshine. It is a fork of
[Artemis](https://github.com/ClassicOldSong/moonlight-android) (Moonlight Noir) built for the Retroid Pocket 6 and
other Android handhelds, and carries [Hestia](https://github.com/MrOz59/hestia-android)'s features except PyroWave, the
TV layouts and the diagnostic report.

It keeps the Artemis 20.2.6-era video path. ClassicOldSong's later frame pacing rework (latest-frame rendering,
unified decoder latency, strict vsync, MediaTek/Qualcomm low-latency flags) regresses on the Snapdragon 8 Gen 2, so
none of it is here.

Athena's package is `local.retroid.athena` (`.debug` for debug builds). It installs
beside Artemis (`com.limelight.noir`), Artemis RP (`local.retroid.artemis`) and Hestia (`com.mroz59.hestia`). Each is
a separate client to the host, so pair Athena on its own.


**Built-in controllers.** Android reports many handhelds' built-in USB gamepads as external, so their back button reaches the game
instead of opening the menu. Settings > Gamepad > Built-in controllers lists the ones Athena treats as part of the device, including
the Retroid Pocket's and the AYN Odin's. "Identify controller" adds any other by pressing a button on it; any entry can be unchecked.

**Keeping frames at 120 fps.** The default frame pacing, "Low latency, keep every frame", gives each decoded frame its own
vsync, using the panel's measured period, instead of letting a late frame replace the next one. On the RP6 at 120 fps,
98-99.9% of vsyncs show a new frame instead of 90-93%, for 2-4 ms of average latency, with no measurable change in power.
That panel really runs at about 119.7 Hz, not 120, so against a 120.00 fps host a frame still goes about once per 3.5 s.
"Limit vsync to double buffering" (off by default) asks Ares to hold games to two swapchain images. Measurements and how to repeat them: [Ares, docs/latency-measurements.md](https://github.com/d3adb5/ares/blob/master/docs/latency-measurements.md).

## What it adds to Artemis

From Hestia:

- Ares session preparation: "Request isolated session" asks the host for a session of its own and sends this
  device's resolution, frame rate, bitrate and HDR before launch, with the reason shown when Ares can't. How it
  isolates (Gamescope, KWin) is the host's setting; on the wire this is still `virtualDisplay=1`.
- Ares status in the host list, the app list and at launch (encoder, display, permissions, last session), with a
  "Restore display" action.
- Stream info for a few seconds after connecting: what Ares captures, the encoder, the GPU, size, rate, codec and
  latency.
- Microphone streaming to hosts that support it, the mouse wiggle on connect as a setting.
- More reliable pairing (no replayed challenges, recovery after a wrong PIN, bounded PIN waits), manual IPv6
  addresses with ports, a direct mDNS fallback when Android's discovery stalls, a fix for late discovery callbacks.
- S Pen and stylus input, settings categories that fold and unfold with the D-pad, no global keyboard accessibility
  service, no phone or storage permissions.

Its own:

- The Retroid Pocket's built-in gamepad counts as internal, so its Back button opens the game menu.
- Microphone echo cancellation, noise suppression (Standard or DeepFilterNet3) and gain control; a microphone
  quality setting (24-128 kbps). It never captures from `UNPROCESSED`, which the RP6 routes to an unwired mic.
- The game menu is a sheet at the right edge, over the game, made for the controller: round switches for the
  microphone, the statistics, the keyboard and zoom, pages that open in place (B goes back one level), "Quit the game"
  asked in its place, and a status line (frame rate, network latency, decode time, bitrate). Switches show their state
  and leave it open; the game gets no input meanwhile.
- Its microphone switch changes the setting itself, so it lasts, and at once in the stream. Retroid Tools does the
  same from its Quick Panel (a switch beside Wi-Fi and Bluetooth) and controller shortcuts, through the shortcut
  action "mic" (`mic/MicActionsService` on retroid-client's `ShortcutActionsService`; its docs/SHORTCUT_ACTIONS.md;
  only Retroid Tools can bind it, and only messages from its uid are answered); Athena tells it every change
  (broadcast `local.retroid.tools.action.ATHENA_MIC`, its signature permission). With the microphone permission
  granted, a stream sets up the mic channel even while the mic is off (nothing is sent), so turning it on mid-stream
  works; a host that didn't set it up says so. `scripts/render-athena-mic-icon.sh` draws that switch's icon.
- The settings' microphone level preview (`preferences/MicPreview`) holds the mic only while its row is on screen and
  the settings are in front (it stops half a second after the row leaves): no privacy dot elsewhere in the settings.
- Echo cancellation, noise suppression, USB microphone boost and the input device change a running stream's
  microphone at once (the capture restarts; the boost doesn't need to), from the settings or Retroid Tools' Quick
  Panel (shortcut actions v3: `mic.echo`, `mic.noise`, `mic.device` choices, `mic.boost` range; the Stream tab's
  `stream.pause_after` choice, `stream.suspend` and `stream.keep_background` toggles, read by the running session at
  its next background or screen off, and `stream.disconnect`, which ends the stream as the menu's Disconnect does,
  while one runs). Changes Retroid Tools
  didn't make are announced with `local.retroid.tools.action.SHORTCUT_ACTIONS_CHANGED`.
- Settings in two panes for a controller: the categories at the left (L1/R1 from anywhere, B from the page), one
  category's settings beside them, each with its value; the focused row shows its whole explanation, and a touch moves no
  row (a page only touched has them all open). Y searches; Help is the last entry. A profile's editor keeps the one
  list with folding categories.
- Host and game lists name their buttons in a line at the bottom (its hints can be tapped): X or a long press slides in
  the tile's actions, Start opens the settings, Y adds a host. Each host says what it plays, or whether it is ready.
- Settings > Host ports (below).
- The stream stays connected behind other apps (Settings, next to Picture-in-Picture: "Keep the stream in the
  background", on by default). Going Home, opening another app or a full-screen video parks the video decoder, mutes
  the game's sound and turns the microphone off. Coming back restarts the decoder on the new surface with a key frame
  from the host. A notification (a foreground service) keeps the session alive and offers Disconnect (Android 13+ asks
  once for the permission to show it). Closing a PiP window and the game menu's Disconnect/Quit end the stream; the
  screen turning off suspends it (below). Launchers that track
  running games (Cocoon) see the game as still running and resume it. Meanwhile the stream is listed in recents
  (a game launched from a shortcut is otherwise hidden there, and Android drops hidden tasks behind Home as soon as
  another app opens, which ended the stream); closing it there ends the stream. Launching the same game again comes back to
  the session; launching another one ends it first. The host keeps sending video meanwhile, so the full bitrate
  keeps flowing over Wi-Fi, until the stream pause below (Ares only).
- Suspend at screen off (Settings, "Continue the stream after the screen was off", on by default with the background
  session): the screen turning off disconnects without quitting, so the game keeps running on the host and the device
  sleeps fully (Wi-Fi locks released, no wake lock). Game and its task stay, the notification says "Suspended"
  (Continue, Disconnect), and `suspend/SuspendedStream` records the stream with the boot count. Back in front, or
  restored after its process died, Game recreates itself, waits for a Wi-Fi or Ethernet address under the launch
  curtain (no limit; B leaves, the game stays on the host) and resumes only (`NvConnection.setResumeOnly`: never
  launches or quits; a game gone or another one running is said on the launch curtain). The screen turning off or Home before
  the resume is up leaves the stream suspended as it was, and the next return continues it. Not in PiP, on an
  external display or on Android 15+ (untested there): the stream ends as before. Retroid Tools' session is
  announced as `suspended` from the suspend until the resume is connected.
- Reconnect after a lost connection (Settings, on by default): an unexpected end of a stream that showed a
  picture (not the host's own, nor a frame conversion error) shows the launch curtain while Athena tries the host's
  port, then resumes only, as above. "Stop trying to reconnect after" (10 s default, 15 s, 30 s) counts from the loss until the host answers;
  the resume then takes the time it needs. No answer, or a third loss within a minute (`suspend/Reconnect`): the
  connection error dialog as before. Behind another app, or as the screen goes off with suspend on, the stream is
  suspended and continues at the return. Not in PiP or on an external display.
- A stream's card in recents that outlived its process (Android restores Game, or starts it over from recents) only
  resumes what the host still runs (`suspend/OldCard`): it never launches the game or quits another one. Leaving
  before that resume is up ends it, unless the stream was suspended.
- When a resume finds the game gone, the launch curtain says so with "Close" (focused) and "Start it", which launches
  it afresh (`suspend/StartQuestion`); it never quits a game started meanwhile (`NvConnection.setKeepOtherGame`). With
  another game running there is only "Close". On an external display the old dialog stays.
- Starting a stream while the host runs another game (shortcut launches through `ShortcutTrampoline`, the grid's
  "Quit and start") asks "<game> is still running": Continue it, Quit it and start the new one, or Cancel
  (`utils/RunningGameReminder`). From a shortcut, Continue goes through Cocoon Imago when it has the patch "Launch a game for another
  app" and the game's .art (the Steam library folder's file, else "<name>.art" there): Cocoon launches it like its
  tile (`net.d3adb5.cocoon.action.LAUNCH_GAME`, permission `net.d3adb5.cocoon.permission.LAUNCH_GAME`, same key), so
  its activity log counts it; when it can't, it sends back Athena's direct resume (`utils/CocoonLaunch`).
- Another game picked while a stream runs or is suspended (`stream/GameSwitch`): that question is the only one, asked
  only when the host still runs the other game; then the old stream ends and the new one starts under the black launch
  screen. Athena declares the capability `switch-game:1`, so a Cocoon Imago that knows it skips its own "Close and
  launch" (which force-stops Athena) and adds a PendingIntent, extra `net.d3adb5.cocoon.extra.KEPT`: Athena sends it
  when the picked game doesn't start (Cancel, an unreachable host), and Cocoon stops tracking that game. Cancel then
  leaves the stream as it was, behind Cocoon. The official Cocoon and older builds do as before.
- Settings "Pause the stream in the background after" (Off, 10 s, 30 s default, 1 min, 5 min; needs the background
  session): an Ares host advertising its stream pause (`x-ares-general.streamPause`, athena-core
  `LiSetStreamPaused`) stops sending video and audio after that long behind another app; the AudioTrack pauses at
  once. Coming back resumes it before the decoder restarts (the host sends an IDR). Other hosts: as before.
- While the host is paused Wi-Fi may rest: Game lets go of its Wi-Fi locks (`stream/WifiLocks`) and pauses with a
  keepalive of 10 s, which slows the control pings (Ares then waits 30 s for a silent client instead of 10); coming
  back takes the locks again before the resume. Settings "Let Wi-Fi rest while paused" (on by default, dimmed
  while nothing pauses); off keeps the locks and the pings as they were.
- Retroid Tools' session record (retroid-client's docs/SESSIONS.md): its `SessionAnnouncer` announces the `stream`
  session (`sessions/StreamSession`: starting, active, paused in the background, suspended at screen off; host label,
  game title, fps, mic), closed when the stream ends; nothing happens without Retroid Tools.
- In-stream notices (session information, controller as a mouse, connection warnings, microphone, clipboard,
  pan/zoom; the slow-connection warning sits at the top right and shrinks to its icon) as Retroid Tools' pills when its
  style says `enabled = true` (retroid-client's `NoticeStyleClient`: the docs/NOTICE_STYLE.md text from Retroid
  Tools' provider `local.retroid.tools.notice`, asked at stream start and on resume, no polling): drawn in the
  stream's view tree at the top edge, 2 or 3.5 s (session information 4 s). No Retroid Tools, a failed call or off: Toasts as before.
- Settings > Look (`look/`): colours (a short list, "Mix your own" last), focus, text size, the stream menu's opacity,
  corners, dim, width and times, animations on or off, a preview and a reset. "Follow Retroid Tools' look" (off by
  default) takes the Quick Panel's values instead, for the menu over the stream, the settings, the host and game
  lists and the dialogs; the rows it decides are dimmed and yours come back with the switch off. It needs a Retroid
  Tools that declares `panel-look:1` (retroid-client's `PanelLookClient`, docs/PANEL_LOOK.md: the call `look` on the
  provider `local.retroid.tools.notice`), asked off the main thread as a list, the settings or a stream comes to the
  front; nothing waits and nothing polls: the last answer counts, Athena's own look if there never was one. Always
  Athena's own: the menu is a sheet at the right, its width, no blur; the launch screen stays black. With nothing
  followed or changed everything is drawn as before, Android's dialogs too.
- `local.retroid.athena.action.MICROPHONE_SETTINGS` (exported alias `.MicrophoneSettings`) opens the settings at the
  microphone, for Retroid Tools' Quick Panel; it reads no extras.
- Local fallback for Steam library shortcuts (Settings > Host > Play locally when away from home, Home
  Wi-Fi name, Games installed locally): on the home Wi-Fi shortcuts behave as before. Elsewhere (another Wi-Fi, no
  network, Wi-Fi off; Wi-Fi still connecting gets 20 s), a host that doesn't answer brings a notice naming the
  reason that counts down 5 s to the game in DroidDeck or GameNative (Play, Stream, Cancel), or says the game isn't
  installed locally. The Wi-Fi name needs the location permission; when Android hides it the notice only asks. No
  name set: nothing plays locally. A host that answers never falls back. Without an emulator the setting says so.

## Ports and protocols

Everything Athena connects to on a host. Settings > Host ports changes each of them for every host; leave a field
blank to use the port the host names, or the default. Set one when a router forwards a port somewhere else. A
change takes effect on the next connection.

| Setting | Protocol | Default | Used for | Blank means |
|---|---|---|---|---|
| HTTP | TCP | 47989 | Host info, pairing (plain HTTP) | 47989, for an address typed without a port |
| HTTPS | TCP | 47984 | App list, launch, quit (TLS, pinned host certificate) | The port in the host's `serverinfo` |
| Ares API | TCP | 47990 | Hestia v1 API: capabilities, permissions, session prepare, status, display restore, stream info (HTTPS, same pinned identity) | HTTPS + 6 |
| RTSP | TCP | 48010 | Stream setup | The port in the host's launch reply |
| Video | UDP | 47998 | Video packets | The port in the host's RTSP SETUP reply |
| Control | UDP | 47999 | ENet control stream, which also carries input | The host's RTSP SETUP reply |
| Audio | UDP | 48000 | Audio packets | The host's RTSP SETUP reply |
| Microphone | UDP | 47996 | Microphone packets, only while the mic is streamed | The host's RTSP SETUP reply |
| Wake-on-LAN | UDP | 9, 47009 | Magic packet | (a list; blank sends none to these) |

Not configurable:

- Wake-on-LAN also goes to 47998, 47999, 48000, 48002 and 48010, shifted by the host's HTTP port (as Moonlight
  does), to each known address and to the broadcast address.
- Discovery uses mDNS (`_nvstream._tcp`, UDP 5353 multicast), fixed by the protocol.
- Two connections don't go to the host: STUN to `stun.moonlight-stream.org` UDP 3478 to learn the external address,
  and the network test in the connection error dialog (Moonlight's test server).

The stream ports reach moonlight-common-c through `LiSetPortOverrides` (our fork,
[d3adb5/athena-core](https://github.com/d3adb5/athena-core), branch `athena`).

## Building

- Android SDK with NDK 27.0.12077973, JDK 21.
- `git submodule update --init --recursive` (also `libs/retroid-client`, Retroid Tools' protocols, compiled as the
  app's own sources; `-PretroidClientDir=<checkout>` builds against another one)
- Microphone noise suppression (DeepFilterNet3) needs Rust with the Android arm64 target and cargo-ndk:
  `rustup target add aarch64-linux-android`,
  `cargo install cargo-ndk`.
- `local.properties`: `sdk.dir=`, and optionally `signing.storeFile`, `signing.storePassword`, `signing.keyAlias`
  for a signed release.
- `./gradlew assembleRelease` → `app/build/outputs/apk/release/`
- Unit tests: `./gradlew testDebugUnitTest`
- Releases: a push to `master` whose Conventional Commits since the last release include a `fix` (patch), `feat`
  (minor) or a breaking change (`feat!`, `BREAKING CHANGE`: major) publishes a signed APK as `vX.Y.Z` at
  [releases/latest](https://github.com/d3adb5/athena/releases/latest) (retroid-client's `ci/next-version.sh`; the
  first is 0.1.0).
  The version shows in Settings > Software Update. Releases and Actions artifacts are kept for a week, tags for good;
  each installs over the last, and an older one over a newer one (the Android versionCode is the same in all).
- Host versions: Athena and Ares may differ. Each addition to GameStream is offered by the host and left unused when
  absent. The additions together have a semantic version of their own, the stream protocol's (`StreamProtocol`; its
  history is in retroid-client's docs/CONTRACTS.md): Ares announces it as `protocol` in its capabilities' `ares`
  object, Athena as the launch parameter `aresProtocol`. The same major works together, and a host that says none
  counts as 1.0.0; with another major no stream starts, and the message says whether to update Ares or Athena. The
  Ares API has a protocol range too (`min_client_protocol`, `max_client_protocol`); a host whose range leaves out
  Athena's is reported as incompatible, and the stream still starts, without the API's features.

## Credits

Athena builds on [Moonlight](https://github.com/moonlight-stream/moonlight-android) (Cameron Gutman, Diego
Waxemberg, Aaron Neyer, Andrew Hennessy, started at Case Western and MHacks),
[Artemis](https://github.com/ClassicOldSong/moonlight-android) by ClassicOldSong and
[Hestia](https://github.com/MrOz59/hestia-android) by MrOz59.
