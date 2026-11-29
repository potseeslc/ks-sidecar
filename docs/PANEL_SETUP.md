# Panel firmware

The plugin requires two Home Assistant ESPHome actions:

- `*_companion_view`: strings `phase`, `speaker`, `color`, `command`, `answer`.
- `*_companion_level`: float `level` in [0, 1].

View phases are `hidden`, `listening`, `thinking`, `speaking`, and `announcement`. `hidden` clears conversation data and restores the normal screen. `speaker` and `color` are reserved, currently empty in the plugin. Levels expire after one second. The panel hides an abandoned overlay after two minutes without a view refresh.

The example `panel/bedroom-companion.yaml` retains its historical filename; it contains no room address or credentials. It extends **ESPControl v2.16.1** for the **Guition ESP32-S3-4848S040** only. Keep its includes alongside it. Build with ESPHome 2026.11.1, the version used for the existing renderer. Other boards need a separate hardware package and layout work. This repository does not ship a universal factory image.

Run the preparation script to fetch the pinned upstream partition table and its license into ignored `panel/upstream/`. This replaces the prototype’s dependency on a sibling checkout. ESPControl uses the PolyForm Noncommercial 1.0.0 license; review it before distributing a combined firmware. The release checklist requires a clean firmware build before publishing any panel binary.

```sh
python3 tools/prepare_panel.py
esphome compile panel/bedroom-companion.yaml
esphome upload panel/bedroom-companion.yaml --device YOUR_PANEL_IP
```

Use OTA on an existing compatible installation; do not erase NVS or change hostname/MAC suffix casually. Back up the panel's settings through its supported UI and preserve the original OTA image. Avoid stock auto-updates overwriting the custom overlay.

`wifi_migration.h` retains the narrow migration from the original companion1 prototype's saved credential key into ESPHome's stable key. It does not contain credentials, overwrite an existing stable record, or delete the old record. Other users should provision their own Wi-Fi through the device setup flow; no compiled station password is included. The migration is not a general promise that arbitrary firmware changes preserve Wi-Fi.

The existing rendering implementation and album-art priority fix have been exercised on the prototype panel. The plugin-to-panel path must still pass end-to-end testing. To roll back the plugin, clear its screen, disable it, and restart the prior bridge if desired. Do not run both writers together.
