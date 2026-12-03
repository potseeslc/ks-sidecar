# Visual editor and layout version 2

The editor is served by the Kiosk Satellite plugin on the Dot, at
`http://<dot-ip>:2325/`. Enable **Visual editor** in plugin settings and copy the
address into a browser on the same LAN. Sign in with that Dot's existing Kiosk
Remote Admin password. The editor's session stays in browser memory only.

## Configure a screen

1. Sign in to load the saved layout. On first use, existing room bindings are
   migrated into an editable draft without changing the screen.
2. Choose six (2×3) or nine (3×3) positions per page. Click a tile to edit it.
   Choose its type, entity, label and colors, then **Save tile**. Drag to swap
   positions, or use **Move** and click a destination.
3. Add pages and use **Subpage** tiles for navigation. All positions are
   user-owned. Include a return link in submenus. Up to three pages are supported.
4. Choose an optional screensaver: None, Clock, Music artwork, or Clock / music
   artwork. None keeps controls visible. The idle timeout is 10–3600 seconds.
5. **Apply to screen** saves the layout on the Dot and waits for the panel's
   acknowledgment. A timeout says it was saved but not confirmed; it does not
   claim success. Use Export/Import for a portable layout backup.

Every layout change uses the existing paired connection; it does not require
another firmware flash. Wi-Fi and pairing are separate from layout storage.

## Supported controls in this beta

- Lights: on/off and brightness detail controls when supported by the entity.
- Switches: light, switch, input_boolean and fan entities, explicit on/off actions.
- Actions: scenes, scripts, buttons, input buttons and automations (conditions respected).
- Optional switch/action confirmation dialogs with custom message and button labels.
- Sensors, presence and door/window status.
- Media: full-screen artwork or playback controls for the plugin's selected
  music player; read-only status for other players, such as a console.
- Subpage navigation, six/nine-position grids and tile colors.

The complete ESPControl catalog remains visible, but unsupported types are
unavailable after connecting. Only advertised options are enabled: media modes and switch/action confirmations.
Other advanced options and custom icons are not supported yet; icons use Auto. This is not full ESPControl feature parity.
Camera, climate, covers, locks, timers, arbitrary webhooks and internal relay
controls have no implemented renderer/action contract in this beta.

## Compatibility and safety

The host validates the versioned document and only sends display data, never HA
entity credentials, to the panel. Firmware advertises `layout_v2`; the editor
won't apply to older firmware. Both sides validate bounds. The panel persists the
validated layout before acknowledgment and uses a separate NVS record from legacy
menus, Wi-Fi and pairing. Old menus remain readable during migration.

The editor exposes only static assets, login, layout and entity-picker endpoints.
It binds port 2325, accepts private/loopback clients, checks numeric local Host and
same-origin writes, and verifies bearer sessions through Kiosk Remote Admin.
It has bounded requests, timeouts and a fixed worker pool. No arbitrary command
proxy or HA token is exposed. Like Kiosk's LAN HTTP admin endpoint, this endpoint
is intended for a trusted LAN; do not publish it to the internet. Disable the
editor setting to close its listener.

A per-configuration random revision prevents stale editor tabs from overwriting
newer layouts, including after plugin restarts. Saved plugin settings retain
unrelated values and secrets.

## Development and validation

Run a disconnected draft preview with:
`python3 -m http.server 18768 --bind 127.0.0.1 --directory editor`.

Tests include Java host schema/action validation, JavaScript grid/migration
validation, firmware menu persistence and display policy, and raw JSON dispatch
of three full nine-tile pages. CI builds the Android plugin and ESP32 firmware.
Physical touch/layout appearance still needs hardware verification when changing
renderers; a protocol acknowledgment is not a visual test.

## Licensing

The editor follows [ESPControl](https://github.com/jtenniswood/espcontrol)'s
preview-and-settings pattern. `editor/catalog.json` derives from revision
`dd159ce2df6b88bea33a3e7919df206762442ae6`. The editor directory and firmware
include PolyForm Noncommercial licensing and required notices. The Android Java
plugin remains Apache-2.0; its combined package declares both licenses.
