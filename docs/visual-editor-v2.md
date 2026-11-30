# Visual editor and layout version 2

This is an implementation checkpoint, not a deployed device feature.

## User experience

The plugin will display a copyable local editor address. The editor follows
[ESPControl](https://github.com/jtenniswood/espcontrol)'s preview-and-settings pattern.
Each page has either six (2×3) or nine (3×3) user-owned positions. No position is
reserved. Select a tile type, choose its entity and options, then save; drag or
use Move to swap positions. Subpage tiles replace arrow-based navigation.
Screensavers are optional: None, Clock, Music artwork, or Clock / music artwork.
None leaves controls visible. Music remains accessible through a media tile.

## Implemented in this checkpoint

- Standalone dark visual editor with all 28 primary ESPControl catalog entries.
- Editable positions, page management, grid selection, submenu links, import/export.
- Versioned document validation, bounded fields/options, safe grid reduction.
- Legacy migration that preserves entity order and reachability of all three pages.
- Device capability checker that rejects unsupported versions and tile types.
- Browser verification of tile editing/moving, guarded grid reduction and None mode.

Run `python3 -m http.server 18768 --bind 127.0.0.1 --directory editor` from the
repository, then open http://127.0.0.1:18768/. Run tests with
`node --test tests/editor/*.test.mjs`.

## Remaining implementation

1. Host the editor on the Dot with authenticated, bounded layout APIs and the
   copyable address in plugin settings. Never expose HA credentials to the editor.
2. Add a real HA entity/icon picker and type-specific preview widgets. Current
   preview symbols are placeholders; the catalog does not imply runtime parity.
3. Negotiate layout version 2 and tile capabilities. Validate on the host and ESP32
   independently, apply atomically, and retain the last working layout on failure.
4. Expand panel storage/rendering to nine configurable positions, typed detail
   controls, submenu navigation and optional screensaver policy.
5. Implement and test every advertised tile's state and action behavior. Keep
   service dispatch explicitly allowlisted. Do not enable a tile merely because
   its catalog entry exists.
6. Verify real hardware, reboot persistence, pause/art retention, voice overlay
   priority and unchanged Wi-Fi before enabling Apply or publishing a release.

The preview's Apply button is intentionally disabled. No new editor code is in
an installable plugin or panel firmware yet. Imported configuration is a draft;
export it to retain it. The three-page limit remains the current panel limit.

## Licensing

`editor/catalog.json` derives from ESPControl at
`dd159ce2df6b88bea33a3e7919df206762442ae6`. The editor directory includes its
PolyForm Noncommercial license and required notice; see `editor/NOTICE`.
Do not describe the combined deliverable as wholly Apache-2.0.
