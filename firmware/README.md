# Standalone firmware foundation

`guition-480.yaml` is the new KS Sidecar display foundation for the Guition
ESP32-S3-4848S040 only. It does not load the ESPControl application, dashboard
editor, HA connection, artwork engine or automatic stock updater.

**Do not flash this foundation as a beta.** It currently renders an offline
clock/waiting screen. Pairing, direct transport, menus, music and authenticated
updates are still being implemented. It has no OTA endpoint; recovery would
require USB. No device has been migrated to this image.

Build with ESPHome 2026.11.1:

```
esphome config firmware/guition-480.yaml
esphome compile firmware/guition-480.yaml
```

Serial Improv is included for browser-installer Wi-Fi provisioning. The name
and partition offsets match the development panel so a later tested OTA
migration can preserve ESPHome's saved Wi-Fi. That preservation is a design
requirement, not yet a tested migration guarantee. No household credentials
are compiled. Timezone is UTC until plugin configuration is implemented.

Keep `panel/` and its known-good image as the prototype rollback path. Ordinary
updates must never use factory erase. Do not restore the experimental raw NVS
backup; use the tested native settings backup/recovery process.

The board configuration retains ESPControl attribution and PolyForm
Noncommercial licensing. See LICENSE and NOTICE.

Local compilation passed on 2026-11-29 with ESPHome 2026.11.1 / ESP-IDF 5.5.6.
Build report: 1,136,935 application bytes (15.6% of slot), 114,535 static RAM
bytes. These are linker figures, not measured runtime heap or PSRAM headroom.
