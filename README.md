# KS Sidecar

A small companion screen for [Kiosk Satellite](https://kiosksatellite.com/): room
controls, music artwork, a clock, and a temporary voice conversation display on
the **Guition ESP32-S3-4848S040, 480×480**.

**Development alpha, not a completed beta or Community Plugins listing.** A real
Game Room tester pair has demonstrated direct pairing, conversation display and
light control. Music playback acceptance, fresh browser installation, physical
recovery checks and the mixed-use pilot remain unfinished. See the detailed
[beta evidence and remaining gates](docs/SIDECAR_BETA.md).

This is an independent project, not an official Kiosk Satellite or ESPControl
product. Kiosk runs on Android; the ESP32 runs the separate Sidecar firmware.

## How it works

```text
Kiosk Satellite on Android (including a headless Echo Dot)
  → KS Sidecar plugin
  → paired, certificate-pinned local TLS connection
  → Guition ESP32 screen
```

The Android plugin uses Kiosk's published SDK for voice events and its existing
Home Assistant connection for device states/actions. Home Assistant is not the
standalone screen transport. No companion bridge server or separate HA token is
needed. Room pages, tile labels, music source and clock settings live in the
plugin; routine menu changes do not require reflashing.

Implemented features include:

- Question/answer display and a speech-reactive activity bar above music.
- A browser visual editor with six or nine tiles per page, submenu links, layout
  import/export and optional screensavers; explicit-target page presets,
  lights/switches, scenes/scripts, readings, and dimmable-light detail controls.
- One selected music player, square artwork, playback controls and volume.
- Clock, brightness and an optional night schedule.
- Local panel discovery, physical pairing approval, diagnostics and signed-update
  development support. Discovery does not automatically trust or pair a panel.

Hardware acceptance varies by feature. The evidence page distinguishes implemented
features, automated tests and physical checks; this list is not a release promise.

## Requirements

- Kiosk Satellite **2026.11.37 or newer** on Android, with voice enabled and an
  existing Home Assistant connection for household controls.
- The exact **Guition ESP32-S3-4848S040, 480×480** board and compatible standalone
  Sidecar firmware. Other ESP32 screens are not supported or tested.
- A USB data cable for first installation and local network access between devices.
- Enable Kiosk's **Show what you said**, **Show the answer**, and **Reactive activity
  bar** settings for the corresponding conversation data.

## Installation

**Not yet listed in Community Plugins.** The directory button below is prepared
for an eligible stable release; it does not establish listing or compatibility.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=potseeslc/ks-sidecar)

### Development setup

1. Read the [screen installation guide](docs/WEB_INSTALLER.md) for the exact board,
   MakerWorld enclosure link, cable requirements and current firmware limitations.
   Public firmware hosting and clean browser onboarding are still pending. Do not
   flash unsigned output from the signed-development build.
2. Download `esp32-companion-alpha` from a successful GitHub Actions build. Extract
   it and install the **inner plugin ZIP** through Kiosk's **Plugin Manager →
   Developer Tools → Install from ZIP**. Review its permissions.
3. With a provisioned Sidecar panel, use the plugin's Connection settings to find
   and select it, or enter its private IP address. A manual address takes precedence.
4. Open pairing on the physical panel. Compare the certificate fingerprint shown
   by the plugin with the panel and approve the matching pairing request. Keep
   pairing credentials private; they are not Home Assistant credentials.
5. Turn off **Preview only** after pairing to enable normal operation. Enable **Enable visual editor**, copy **Visual editor address (copy into browser)**
   into a browser on your LAN, and sign in with the kiosk’s Remote Admin password.
   Choose six or nine tiles, tile types, entities and submenu targets, then use
   **Apply to screen** and wait for acknowledgement. Use **Export layout** for a
   backup. Screensavers are optional; **None** keeps controls visible. Choose the
   music player separately under Music.
6. Test a new question, room control and music playback on the tester pair. Confirm
   the answer stays above album art and the normal display returns after dismissal.

Ordinary updates must preserve Wi-Fi and pairing. A **first-install factory bundle
requires erasing prior device state** and is not a settings-preserving update. See
[development updates and recovery](docs/DEVELOPMENT_USB_UPDATE.md). Keep a verified
recovery image and backup before changing firmware.

### Existing ESPControl prototype

The previous ESPHome-action transport remains available as a legacy mode. Its
`*_companion_view` and `*_companion_level` actions apply only to the custom
ESPControl overlay, not standalone Sidecar. See [legacy panel setup](docs/PANEL_SETUP.md).
Stop any old bridge targeting the same panel before enabling the plugin. Do not
configure both transports to drive one screen concurrently.

## Data and permissions

Conversation text and normalized activity levels travel directly across the LAN
to the paired panel. No microphone audio, tool output or conversation history is
forwarded. The bar represents activity, not an audio waveform recording. The
plugin starts hidden instead of replaying a conversation already in progress.

The plugin's `ha` capability can act as Kiosk's configured Home Assistant user;
installed plugins must be trusted. Entity bindings remain on Android; the panel
sends tile intents rather than arbitrary service names. Artwork is obtained by
the host and sent as bounded image data, without sharing HA credentials with the
panel. Direct networking is not sandboxed by SDK capability declarations.

## Current limitations

- One paired panel per plugin instance, one supported board and one music source.
- No speaker name/color: the documented voice API lacks a match tied to the current
  utterance. Face detection is not substituted for voice identity.
- Cached menus are display-only while disconnected; remote actions are disabled
  and taps are not queued for later execution.
- No camera feed, photo gallery, lyrics engine or generic dashboard renderer.
- Signed update receiver and recovery have tester evidence, but the complete
  release-download workflow and clean first-install experience remain pending.
- Physical display checks and the 48-hour mixed-use pilot are not complete.

## Source layout

- `src/`: Android plugin and direct transport, settings, controls and update logic.
- `firmware/`: standalone Sidecar firmware and development build profiles.
- `panel/`: legacy ESPControl overlay and example configuration.
- `bridge/`: legacy Python proof of concept; not required for standalone Sidecar.
- `site/`: local web installer and setup guide; not yet a public firmware release.
- `sdk/`, `tools/`: pinned published SDK, build tooling, packaging and tests.

## Build and test

Install JDK 17+ and the Android SDK with `platforms;android-35` and
`build-tools;35.0.0`. Set `JAVA_HOME` and `ANDROID_HOME`.

```sh
python3 tools/build.py --android-platform 35
python3 tools/test.py
node tools/test_site_setup.cjs
python3 -m pip install -r bridge/requirements.txt
python3 -m unittest discover -s bridge -p 'test_*.py'
```

The plugin build emits a ZIP, SHA-256 checksum and manifest under `dist/`. SDK
interfaces are compile-time dependencies and are not bundled into the plugin.
GitHub Actions runs plugin and firmware checks. Official plugin release assets
must be built/uploaded through the release workflow, not manually attached.
Firmware packaging and signing commands are in the [installer guide](docs/WEB_INSTALLER.md).
A passing build alone does not establish physical compatibility or release readiness.

See the [release checklist](docs/RELEASE_CHECKLIST.md) and [contributing guide](CONTRIBUTING.md).

## License and credits

The independent Android plugin, reference bridge and published Kiosk SDK/build
tooling use **Apache-2.0**; see [LICENSE](LICENSE) and [NOTICE](NOTICE).
Credit to **Xavier Larrea** for the Kiosk SDK and tooling.

The **firmware in `firmware/` and ESPControl-based panel integration in `panel/` are separately licensed under
PolyForm Noncommercial 1.0.0**, with credit to **jtenniswood**. See
[panel/LICENSE](panel/LICENSE), [panel/NOTICE](panel/NOTICE),
[firmware/LICENSE](firmware/LICENSE), and [firmware/NOTICE](firmware/NOTICE). Noncommercial use,
modification and redistribution are permitted subject to its terms; commercial
use requires separate permission from the relevant rights holders. It is
source-available, not OSI open source. The root Apache license does not relicense
ESPControl or the panel derivative.

No Kiosk Satellite application implementation is bundled. The independent plugin
uses the published SDK under the application's [plugin exception](https://github.com/jxlarrea/kiosk-satellite/blob/main/PLUGIN-EXCEPTION.md).
ESPHome and other firmware dependencies retain their own licenses. Before shipping
combined firmware binaries, audit their dependency licenses and include required
notices; this release currently distributes no panel binary.

See [Community Plugins submission requirements](docs/COMMUNITY_SUBMISSION.md).
