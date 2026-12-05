# ESPControl tile parity

Target: the complete ESPControl tile set and option behavior, not only the Game Room entities.

## Baseline

Source: [ESPControl](https://github.com/jtenniswood/espcontrol/tree/dd159ce2df6b88bea33a3e7919df206762442ae6), revision `dd159ce2df6b88bea33a3e7919df206762442ae6`. Local catalog: `editor/catalog.json`. This pins the audit; it is not a claim about future upstream versions.

The catalog has **28 tile types and 89 option entries**. Sidecar alpha30 implements a subset of eight types. Even these eight lack some upstream domains, visual options, confirmations, and interaction modes. Merely enabling the dropdown does not provide parity.

| ESPControl tile | Options in catalog | Sidecar alpha30 |
|---|---:|---|
| Action (`action`) | 9 | Partial implementation |
| Alarm (`alarm`) | 7 | Not implemented |
| Date & Time (`calendar`) | 2 | Not implemented |
| Climate (`climate`) | 4 | Not implemented |
| Cover (`cover`) | 3 | Not implemented |
| Switch (`default_switch`) | 6 | Partial implementation |
| Doors & Windows (`door_window`) | 1 | Partial implementation |
| Fans (`fan_speed`) | 0 | Not implemented |
| Garage Door (`garage`) | 6 | Not implemented |
| Gate (`gate`) | 2 | Not implemented |
| Camera Card (`image`) | 6 | Not implemented |
| Internal Switches (`internal`) | 1 | Not implemented |
| Lawn Mower (`lawn_mower`) | 1 | Not implemented |
| Lights (`light_brightness`) | 0 | Partial implementation |
| Lock (`lock`) | 1 | Not implemented |
| Media (`media`) | 15 | Partial implementation |
| Presence (`presence`) | 1 | Partial implementation |
| Trigger (`push`) | 0 | Not implemented |
| Screen Lock (`screen_lock`) | 1 | Not implemented |
| Screensaver (`screensaver`) | 0 | Not implemented |
| Sensor (`sensor`) | 8 | Partial implementation |
| Slider (`slider`) | 0 | Not implemented |
| Subpage (`subpage`) | 2 | Partial implementation |
| Timer (`timer`) | 0 | Not implemented |
| Vacuum (`vacuum`) | 1 | Not implemented |
| Weather (`weather`) | 6 | Not implemented |
| Webhook (`webhook`) | 1 | Not implemented |
| Wifi Sharing (`wifi_qr`) | 5 | Not implemented |

## Architectural boundary

The existing renderer in `firmware/components/sidecar_display` reduces tiles to toggle, action, status, media, playback, and submenu kinds. Its state transport carries a short value, active/available flags, and brightness. Its intent protocol accepts on/off, activate, brightness, and a few media actions. It cannot represent the rest of the upstream controls without additional contracts.

Upstream `components/espcontrol/button_grid.h` assembles dedicated modal, climate, fan, cover, alarm, timer, media, vacuum, and other implementations. `button_grid_ha.h` uses the ESPHome native Home Assistant API for state subscriptions and service responses. Directly reusing that implementation currently also means using that HA connection. Replacing that transport with the Dot is a separate integration project, not a one-line renderer import.

Two viable paths:

1. **Reuse the full upstream UI**, retaining its native HA connection, and integrate the Kiosk voice/music companion overlay. Expose the upstream editor through the plugin's entry point. Preserve license/attribution and pin upstream. This is the shortest route to matching actual upstream behavior; it adds a panel HA pairing and restores more native ESPControl responsibilities.
2. **Keep Dot-only Sidecar** and port the UI and option semantics behind explicit host capabilities. This preserves the present architecture but needs staged renderer, transport, persistence, action-validation, and editor work for every type. A common schema alone does not implement those behaviors.

**Decision (2026-11-30): Dot-only Sidecar.** The user explicitly selected staged ports. The ESP32 remains a Kiosk companion; it must not establish a separate Home Assistant connection. Reuse upstream design and option semantics through the host-managed transport.

## Acceptance requirements for either path

- All 28 types are selectable when their prerequisites exist. Types without suitable hardware or configured services explain the missing prerequisite.
- Preserve all option values through editor save, restart, export/import, and firmware update. Preserve existing layout, Wi-Fi, pairing, and credentials.
- Six/nine positions remain fully user-owned; submenus must have a usable return path.
- Keep optional screensavers, full-screen artwork, and conversation overlay priority. Paused music must retain its artwork until the configured idle transition.
- Test option behavior, not only catalog presence. Verify the state the user sees and the exact service/arguments sent for each interactive mode.
- Use mock entities for lock, alarm, garage, gate, vacuum and other moving/access-control equipment; do not exercise household devices incidentally during development.
- Preserve confirmations and PIN requirements. Never silently drop an upstream confirmation option.
- Keep credentials such as alarm codes, Wi-Fi passwords and webhook headers out of diagnostics, screenshots, public fixtures and logs. Define explicit backup/export treatment.
- Validate numeric bounds and dynamic device capabilities (temperature limits, number step, cover position, fan speed, supported media actions).
- Camera tiles require image retrieval/decoding, fit/fill and refresh policies; a status label is not camera support.
- Weather modes require forecast or sensor inputs as selected; current temperature alone is not forecast parity.
- Internal switches require actual local relay hardware/configuration. The current Guition test panel must not present an invented relay.
- Trigger, screen lock, screensaver and Wi-Fi sharing are local behaviors, not generic HA service tiles.
- Benchmark memory, frame responsiveness, reconnects and update/rollback with populated pages before flashing the test panel.

## Delivery order after architecture selection

1. Establish the renderer/transport integration with one switch, one read-only sensor, one submenu and the existing companion overlay.
2. Complete lights, switches, actions, numeric/select controls, fans and media options.
3. Complete climate, covers, gates/garages, locks/alarms and confirmations/PIN flows with mock-service tests.
4. Complete timers, vacuum/lawn mower, weather, camera and local utility types with their prerequisites.
5. Run full option persistence and interaction matrix, physical test on the Game Room panel, then expose completed capabilities in the plugin editor.

No parity firmware has been deployed by this audit. Alpha30 remains the live baseline.

## Stage 1 implementation

Switches add input_boolean and fan on/off. Actions add button/input_button press and automation trigger (conditions respected). Sensor/presence/door-window support sensor and binary_sensor values. Confirmations offer on/off/both for switches and required for actions, with message and Yes/No captions. Firmware advertises `confirm_tiles`; the host refuses confirmation layouts on older firmware. Dialogs expire after 30 seconds and cancel on disconnect, configuration replacement, voice activity or a changed device state. Brightness commands use the same confirmation path.

Full fan-speed, numeric/select, climate and other dedicated tiles remain later stages. No direct panel-to-HA connection is introduced.
