# Standalone Sidecar release checklist

This checklist applies to the standalone Game Room development pair. It does not
mark the project beta-ready. Detailed historical evidence lives in
[SIDECAR_BETA.md](SIDECAR_BETA.md); the legacy ESPHome-action setup is separate.

See the [2026-12-02 four-gate review](RELEASE_GATES_20261202.md) for historical recovery tests, the December 3 acceptance update and outstanding release work. Historical checkmarks below retain their original scope.

## Automated and build evidence

Verified on `2a1286e` (alpha.23), CI run `46349053019`:

- [x] Published SDK/plugin build and behavior tests pass.
- [x] Reference bridge regression tests pass.
- [x] Standalone and signed-development firmware profiles compile.
- [x] Bounded parsing, session/replay, transfer failure and boot-health tests pass.
- [x] Real signed factory tests reject wrong keys, forged metadata, tampered apps,
  different source builds and saved OTA state.
- [x] Simulated installer gates reject wrong-board/OTA/multipart manifests and
  unavailable Web Serial; these are not browser flashing tests.
- [ ] Final-release credential/artifact scan of tracked source AND published files.
- [ ] Complete dependency/license inventory for the exact released firmware binary.
- [ ] Final tested commit, release version, minimum Kiosk version and asset provenance
  agree. Do not infer release approval from a development branch's green checks.

## Hardware evidence and outstanding checks

- [x] Direct TLS pairing and authenticated connection on the tester.
- [x] User confirmed room tiles, question/answer and Lights off/on with matching state.
- [x] Plugin updates preserved saved settings and reconnected; latest alpha.24.
- [x] Signed firmware update preserved Wi-Fi, TLS identity and pairing.
- [x] Legacy/new protocol negotiation verified in both directions.
- [x] Wrong-key firmware rejection, disconnected/stalled transfer recovery and
  failed-health rollback tested on the panel.
- [x] Discovery found the panel; disabling during discovery stopped owned workers.
- [x] Preset confirmation appended a page without changing existing pages; cancel
  added nothing; original tester configuration restored afterward.
- [ ] Visually verify idle previews/announcements on alpha.23 and resolve the reported
  apostrophe square with the exact failed text or photo.
- [ ] Select and test a real music source: rotating artwork, playback/volume,
  question during playback, dismiss and return without covering the answer early.
- [ ] Physically verify dimmable-light controls, long/scrolling answers, touch dismiss,
  clock/night brightness, offline cached pages and disabled remote actions.
- [ ] Clean browser USB installation with full erase, Wi-Fi provisioning and first
  physical pairing using only the published instructions.
- [ ] Verify the plugin's real release-download/review/install/health workflow.
- [ ] Power interruption during update and documented USB recovery on the tester.
- [x] Host-only reboot and panel-only reset reconnect while the other device stays powered.
- [x] Actual 25-second host Wi-Fi outage recovers the authenticated panel connection.
- [ ] Simultaneous cold-start, panel/router network loss and HA/music outages.
- [ ] 48-hour mixed-use pilot with measured memory/reconnect behavior and no stuck
  overlays, unwanted action replay or watchdog resets.

Code tests and API readback do not check touch behavior, display quality or audio.
Keep unverified physical checks open until observed. Bedroom remains out of scope.

## Publish

- [x] Document [signing custody and recovery boundaries](SIGNING_AND_RECOVERY.md).
- [ ] Provision the dedicated release identity and verify its protected backup by
  restoration; do not use a disposable/development key as the release identity.
- [ ] Include applicable firmware/plugin licenses, required credits, source version,
  supported-board limits, checksums and signed application metadata.
- [ ] Stage and inspect the guide plus exact tested factory/plugin artifacts.
- [ ] Build/upload plugin release assets from that commit using GitHub Actions;
  uploader must be `github-actions[bot]`, not a manually attached ZIP.
- [ ] Keep unfinished builds draft/prerelease. Community Plugins requires an eligible
  stable release; do not promote or submit solely to satisfy its validator.
- [ ] Run the upstream validator and follow the owner submission procedure in
  [COMMUNITY_SUBMISSION.md](COMMUNITY_SUBMISSION.md).

No listing, stable release, or merge is implied by this checklist.
