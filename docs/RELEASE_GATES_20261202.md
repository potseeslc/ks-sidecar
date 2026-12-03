# Release gate review — 2026-12-02

Status: development alpha.32; not approved for stable publication or submission.
Scope: Guition ESP32-S3-4848S040 and tester Kiosk host only. Other screens unchanged.

## 1. Automatic recovery

Implemented in `SidecarStateSubscription`: retry initial failures with 2–30 second
backoff; require a full snapshot within 15 seconds; clear stale states on lost
subscriptions; allow host-managed resubscription; ignore old callbacks; stop owned
subscriptions when disabled. Quiet healthy feeds do not expire. This retries reads,
never device actions. Optional SDK status tiles cannot block recovery.

Plugin build and behavior tests pass for commit `b9bdfdd`,
[Actions run 47002847717](https://github.com/potseeslc/ks-sidecar/actions/runs/47002847717).
Tests cover initial failure, backoff, missing snapshots, stale callbacks/events,
acknowledgement ordering, quiet feeds, automatic reconnect, lost state and close.
The first run caught an optional-status-surface failure; corrected before deployment.

Alpha.32 installed on the tester with unchanged layout. Seven configured entities
received and paired panel ready. A real 35-second host Wi-Fi interruption recovered
both state feed and panel without manual plugin restart; recovery was observed
27.6 seconds after re-enabling Wi-Fi. This validates one outage, not every failure
mode or the original unexplained incident's root cause.

## 2. Reliability

A 48-hour read-only observation started after the outage test. Every five minutes
it checks room-feed status and panel readiness, plus host process/memory when USB
is available. Logs contain status and measurements, not conversation or credentials.
A sleeping/disconnected monitoring Mac creates an observation gap, not a pass.

Baseline host application PSS was 105,938 KiB. This is the whole Kiosk application,
not plugin-only memory. A single reading does not establish a leak or memory budget.

Still pending: completed mixed-use interval; simultaneous cold-start; isolated HA
and music outages; panel/router outage; physical checks for stuck overlays, touch,
action replay and screen resets. A periodic HTTP check cannot verify visual behavior
or detect every intervening failure. Prior successful reboot/OTA tests remain
historical evidence, not repetitions on alpha.32.

## 3. Fresh installation

Updated the guide to the actual visual editor: six/nine tiles, subpage links,
optional screensavers, Apply acknowledgement and layout export. Older firmware/USB
notes now explicitly identify their historical scope.

Still pending: full-erase browser USB installation of the exact signed candidate,
Wi-Fi provisioning, first pairing, controls and update/recovery using only those
instructions. Existing-device updates are not first-install evidence. Private
settings/layout backups exist before any destructive test. No erase performed in
this review.

## 4. Release packaging

Verified alpha.32 plugin ZIP against its Actions checksum:
`b14fbf2e1506252f36351a774b33ad6dbb598cc4fad290bd01dff352fff16b28`.
Package includes root license, editor license/notice and Gson, Java-WebSocket,
SLF4J and dnsjava notices. Manifest retains Apache-2.0 AND PolyForm-Noncommercial-1.0.0;
this is not an all-Apache package or full ESPControl feature parity.

A limited tracked-source and ZIP scan found no private-key blocks, common GitHub
secret tokens or AWS access IDs. No sensitive-name candidates in tracked files.
This is not proof that arbitrary secrets cannot exist. Final firmware binary scan
and linked-dependency license inventory remain required.

Manifest minimum Kiosk version `2026.11.37` is a published, non-prerelease
[upstream release](https://github.com/jxlarrea/kiosk-satellite/releases/tag/2026.11.37).
Only the historical alpha.1 draft release exists; alpha.32 is an Actions artifact,
not a published stable release. Final signing-key custody/recovery policy, final
artifact provenance, fresh installation, stable Actions-uploaded assets and upstream
submission validation remain open. No listing submission or stable release made.

## Follow-up: alpha.33 editor and inventory checks

All three alpha.32 jobs completed successfully. Setup review then found the entity
picker still filtered out supported fan/helper/button/automation domains. Alpha.33
uses the same domain rules as layout validation; its plugin tests passed in
[run 47003482262](https://github.com/potseeslc/ks-sidecar/actions/runs/47003482262).
It is installed on the tester. The live editor now returns all twelve supported
domains, including fan, input_boolean, button, input_button and automation. Layout
is unchanged, panel ready and seven configured entities received. No actions were
sent to those entities during the picker check.

Alpha.33 ZIP SHA-256:
`cd631cbce3f731ef8180124098348d60c5d4cfc77abee673abb4ef34f8560b1c`.
The 48-hour observer was deliberately restarted for this candidate; the short
alpha.32 observations are preserved separately, not counted toward alpha.33's
48 hours. Each new sample records the installed plugin version.

[The development firmware inventory](audit/firmware-development-inventory.json)
records 66 archives referenced in the linker memory map, with archive and output
hashes. Its ELF hash matches the recorded tester firmware
`f1f99f5aa01d17427dc5c4053383ff5fd68b8be101fee24995484c614f6fb23e`.
The inventory tool excludes LOAD-only and discarded-section listings and refuses
unknown archive roots. It does not assign licenses, determine retained bytes or
replace the manual audit; generated source, fonts and ROM dependencies still need
separate treatment. Do not call this a complete SBOM or license clearance.

## Follow-up: signed installer notice bundle

All three alpha.33 CI jobs completed successfully. Reviewing the compiler/IDF
inputs identified Cadence/Tensilica permission notices embedded in ESP32-S3 Xtensa
configuration headers, missed by the filename-only notice collector. Staging now
includes these notice-bearing headers; regression tests cover that selection.

The exact current signed tester application and alpha.33 plugin were staged
locally with `build_site.py`. RSA verification passed; the packager verified the
application against the build and assembled the first-install image. All staged
firmware checksums and 169 notice-index source occurrences verified, covering
112 distinct notice files including nine Xtensa headers. No private signing key
was needed or copied into staging. This remains a development-key bundle and was
not published or flashed. Binary HAL licensing, other embedded notices and the
final release-key policy remain explicit audit items.
