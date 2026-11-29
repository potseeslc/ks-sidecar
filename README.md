# ESP32 Companion for Kiosk Satellite

An experimental, headless Kiosk Satellite plugin that sends a voice conversation to a small ESPHome/LVGL screen. Keep your panel's normal controls and album art, then temporarily show what you said, the answer, and a speech-reactive activity bar.

**Status: development alpha.** The earlier Mac-based bridge and 480×480 panel renderer have been used on real hardware. The new Android plugin is a replacement for that bridge and needs an end-to-end hardware acceptance test before a stable release. It is not an official Kiosk Satellite or ESPControl product.

## How it works

```text
Kiosk Satellite on Android (including a headless Echo Dot)
  → ESP32 Companion plugin
  → authenticated Home Assistant ESPHome actions
  → custom panel firmware with an LVGL conversation overlay
```

The plugin runs on the Android kiosk, **not on the ESP32**. It uses the published SDK instead of Kiosk's private companion WebSocket protocol. No extra bridge server or separate Home Assistant token is needed. Kiosk manages the HA connection.

## Requirements

- Kiosk Satellite **2026.11.37 or newer**, with native voice enabled and connected to Home Assistant.
- Compatible ESPHome panel firmware exposing `*_companion_view` and `*_companion_level` actions.
- The included firmware example targets the **Guition ESP32-S3-4848S040, 480×480**, based on ESPControl v2.16.1. It is not universal ESP32 firmware.
- Enable the kiosk's **Show what you said**, **Show the answer**, and **Reactive activity bar** settings for the corresponding data to be available.

## Install an alpha build

1. Download the `esp32-companion-alpha` artifact from a successful GitHub Actions build. Extract that artifact; the inner plugin ZIP is the installable package.
2. In Kiosk Satellite, open **Plugin Manager → Developer Tools → Install from ZIP**. Review the permissions and install the inner ZIP.
3. Enter the panel's actual ESPHome action names in the plugin's settings, **without** `esphome.`. Example: `example_panel_companion_view` and `example_panel_companion_level`. Find yours under Home Assistant **Tools → Actions**.
4. Enable the plugin. **Dry run is on by default** and performs no screen writes.
5. Stop any old companion bridge targeting this panel before switching Dry run off. Run **Preview conversation**, then test a real question and pause while speaking.
6. Check that the answer remains above album art, the bar settles during silence, and the normal screen returns afterward. **Clear companion screen** dismisses it manually.

Do not send the old bridge and the plugin to the same panel at the same time. Use a tester kiosk and test panel for initial acceptance.

## What is included

- `src/`: Android plugin, with bounded text, coalesced delivery, one outstanding HA call, retry backoff and no conversation logging.
- `panel/`: existing ESPControl overlay and firmware example, including album-art priority and a two-minute disconnect watchdog.
- `bridge/`: legacy Python proof of concept, retained as a configurable reference and fallback. It uses an internal Kiosk protocol and is not required by the plugin.
- `sdk/`, `tools/`: official Apache-2.0 SDK/build tooling, pinned in `SDK_UPSTREAM.txt`, plus project tests.

The plugin forwards no audio, tool output, or conversation history. The reactive bar uses a normalized level value, not a waveform recording. Conversation text crosses your LAN through Home Assistant. The `ha` capability can make HA API calls as Kiosk's configured user; users must trust installed plugins.

## Current limitations

- Recognized speaker name/color is not yet forwarded: the documented `voice.text` event does not include it. The panel accepts those fields, but this alpha leaves them empty rather than guessing a person.
- One panel per plugin instance. No automatic panel firmware flashing or device discovery yet.
- Existing conversations are not replayed when the plugin starts. Begin a new voice turn.
- On plugin disable/crash, host permissions are revoked immediately. The panel's watchdog clears a stranded overlay within two minutes. Clear the screen before disabling when possible.
- HA outages can delay delivery. Updates are coalesced rather than queued indefinitely, and stale levels decay on the panel.
- Panel firmware remains custom. Stock firmware updates may remove the overlay. Back up settings and keep a known-good OTA image before changing it.

## Build and test

Install JDK 17+ and the Android SDK, with `platforms;android-35` and `build-tools;35.0.0`. Set `JAVA_HOME` and `ANDROID_HOME`.

```sh
python3 tools/build.py --android-platform 35
python3 tools/test.py
python3 -m pip install -r bridge/requirements.txt
python3 -m unittest discover -s bridge -p 'test_*.py'
```

The build produces a plugin ZIP, SHA-256 checksum, and standalone manifest under `dist/`. SDK classes are compile-time dependencies and are not bundled into the plugin. GitHub Actions builds and tests the same package. A release should attach those three files only after the hardware checklist passes; do not claim stable compatibility based on compilation alone.

See [panel setup](docs/PANEL_SETUP.md), [release checklist](docs/RELEASE_CHECKLIST.md), and [contributing](CONTRIBUTING.md).

## License and credits

Apache-2.0 for this project and the published Kiosk plugin SDK/build tooling; see [LICENSE](LICENSE) and [NOTICE](NOTICE). The panel example fetches [ESPControl](https://github.com/jtenniswood/espcontrol/tree/v2.16.1) and ESPHome separately; their licenses remain their own. No Kiosk Satellite application implementation is bundled. This plugin uses its independently published SDK.
