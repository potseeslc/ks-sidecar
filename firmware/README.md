# Standalone firmware foundation

> Current status (2026-12-02): this document includes historical foundation-stage
> notes below. The tester now supports paired room controls, voice, music, the
> visual editor and signed development OTA with rollback. These do not establish
> public-release readiness. Follow [the release checklist](../docs/RELEASE_CHECKLIST.md) for current gates;
> USB remains the recovery path. Older “no OTA” or “menus pending” statements
> describe earlier builds, not the current tester.


`guition-480.yaml` is the new KS Sidecar display foundation for the Guition
ESP32-S3-4848S040 only. It does not load the ESPControl application, dashboard
editor, HA connection, artwork engine or automatic stock updater.

**Do not flash this foundation as a beta.** It currently renders a clock and guided pairing screens. The Game Room test
panel runs this image for pairing validation. Menus, music and authenticated
updates are still being implemented. It has no OTA endpoint; development updates
and recovery currently require USB. It is not ready for ordinary installation.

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

Hardware migration on the development panel preserved Wi-Fi. Its TLS identity
endpoint responds and the Android plugin successfully inspects its certificate.
Physical pairing acceptance, credential persistence across restart, and operational
voice/control traffic still need validation. The clock is temporarily UTC.

## Renderer integration in progress

`sidecar_display` now compiles into the image, initially hidden behind the setup
screen. Its main-thread API provides a six-tile, two-column room grid; a separate
scrollable answer/transcript overlay; and bounded music text fields. The policy
keeps conversations above music, remembers dismissal for the current turn, and
clears transient state on disconnect. Native tests exercise these transitions.

This is not yet an operational menu: authenticated messages, three-page navigation,
button intent dispatch, artwork decoding, activity-level animation and host-local
clock updates remain to be connected. All tile buttons are intentionally disabled.
Do not call these LVGL setters from the HTTP task; a bounded main-thread handoff is
required. Byte limits in the renderer are memory guards, not a substitute for the
protocol's UTF-8/codepoint validation. Physical rendering acceptance is pending.
