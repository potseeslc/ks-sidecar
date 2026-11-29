# Release checklist

## Automated

- [ ] Published SDK compiles; plugin DEX package validates and is under 4 MB.
- [ ] Privacy, Unicode bounds, level validation/expiry, late-event suppression, single in-flight delivery, backoff, dry-run and stop tests pass.
- [ ] Reference bridge tests pass.
- [ ] Scan tracked files for credentials, household IP addresses, IDs, local paths and generated artifacts.
- [ ] Confirm version, minimum Kiosk version and license notices.
- [ ] Compile panel firmware from a clean checkout before distributing any panel binary.

## Hardware on a tester kiosk

- [ ] Install ZIP through Plugin Manager; enable in dry run with zero panel writes.
- [ ] Set view/level action names; preview on the intended test panel.
- [ ] Speak, pause, and ask a question; confirm transcript, streamed answer and reactive levels.
- [ ] Start music; ensure voice remains visible through the answer and album art returns after dismissal.
- [ ] Touch close; ensure the current conversation stays dismissed.
- [ ] Test two turns, cancellation, a long answer, HA disconnect/reconnect and panel reboot.
- [ ] Confirm plugin disable/crash clears the display by watchdog and sends no further actions.
- [ ] Verify action-button/headless Dot behavior, not only a tablet with its UI open.
- [ ] Confirm background mode remains functional after a Dot reboot.

## Publish

Build from the exact tested commit; attach `esp32-companion-VERSION.zip`, its `.sha256`, and `kiosk-satellite-plugin.json`. Mark pre-1.0 builds as prereleases and list untested hardware. Keep the plugin ID and action IDs stable. Submit to the upstream Community Plugins index only after hardware acceptance and review. No such submission is automatic.
