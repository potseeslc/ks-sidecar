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

## Acceptance update — 2026-12-03

This update supersedes the earlier candidate/version and notice-count summaries;
historical tests above retain their original scope. The tester remains alpha.33.
Alpha.34 is built and browser-tested but not installed, preserving the uninterrupted
alpha.33 observation. No stable release or upstream submission has occurred.

| Requirement | Latest evidence | Remaining boundary |
|---|---|---|
| HA recovery | On alpha.33, temporarily replacing only the tester's HA endpoint with an unused loopback port recovered in 2.0 seconds after restoration. A failed-start case recovered in 12.2 seconds without another plugin restart. Exact original endpoint restored. | Client-local disconnection, not HA server or router failure; physical offline taps untested. |
| Editor round trip | Six tiles with screensaver disabled, then nine tiles with a ninth real binding, both acknowledged by the panel. Stale revision rejected with saved layout unchanged. Original layout restored. | API acknowledgement does not prove rendering or touch behavior. |
| Editor access | Missing/invalid credentials rejected; foreign-origin requests rejected; authenticated read still worked and layout/revision stayed unchanged. | Narrow access-boundary checks, not a security audit. |
| Unapplied drafts | Alpha.34 keeps imports dirty and exports from clearing dirty state. Browser emitted beforeunload on both flows. | Local browser test; candidate still awaits tester deployment. |
| Reliability | 242 five-minute samples through 2026-12-03T20:36:08Z; observer process confirmed live. The latest panel-ready and room-feed checks passed. | Approximately 20 hours, not 48; periodic checks cannot establish absence of transient visual or touch faults. |
| Installer notices | Shared Xtensa sources added; staged development bundle now includes 151 distinct notice files. All 66 archived build-input hashes matched the inventory. | Notice correspondence is not complete license clearance; development signing identity remains unsuitable for public release. |
| Signing/recovery | [Procedure documented](SIGNING_AND_RECOVERY.md). | Dedicated release identity and protected backup restoration remain unverified. |

### Candidate provenance

Alpha.34 was built at `6a0760ca09997b0cc8734b95ffc51b9ef39385c5` in
[Actions run 47196707527](https://github.com/potseeslc/ks-sidecar/actions/runs/47196707527).
All three jobs passed. Downloaded plugin checksum matched, manifest version matched,
and the ZIP's editor module matched the browser-tested source byte for byte:

`8e1d884edf8349d5673b6c64cd18a00a90b5ae7e24b6d570e4d108816865013c`

Commit `4d660bc` additionally requires editor syntax/layout checks before release
packaging. Its eight layout tests passed locally; no release workflow was invoked.
This workflow-only change does not change the installed plugin or firmware.

### Next acceptance gates

Finish the existing observation before installing the editor-only candidate and
checking its saved configuration. The original 48-hour elapsed deadline is
2026-12-05T00:29:53Z; reaching that time alone will not prove mixed-use acceptance.
Keep fresh erase/provisioning/pairing, physical touch/display checks, real interrupted
power recovery, exact release licensing/provenance and stable submission open in
the [checklist](RELEASE_CHECKLIST.md). Do not erase the working tester to manufacture
first-install evidence when physical provisioning cannot be completed.

### Font notice correspondence

[Font input/notice records](audit/firmware-development-font-notices.json) now cover
the three configured TTF files and LVGL Montserrat 16/20 source files. Staged
notices match source hashes for Roboto, Material Design Icons, Montserrat and
Font Awesome. LVGL source options explicitly include Font Awesome glyphs. This
records observed source/notice correspondence, not final retained-glyph analysis
or complete firmware license clearance. Exact final-release font pinning remains
open. Although MDI reports Version 1.0 internally, both the font and notice were
subsequently verified byte-for-byte against upstream v7.4.47 commit
`57b567a448bd579892174cd47c47f9e187ea56c6`; the audit record includes that pin.

### Reconnect diagnostics candidate — alpha.35

The December 3 22:06 UTC sample showed the panel connection counter increase from 48 to 50 while the host process stayed unchanged and the panel was ready again. Five-minute samples cannot establish the outage duration or cause. The installed alpha.33 replaces its connection status after recovery. Alpha.35 retains a bounded, process-local transport-reset count plus the last fixed reason and elapsed seconds after reconnection. This includes failed connection attempts and intentional transfer cancellation; it is not an unexpected-disconnect counter or a root-cause diagnosis. It stores no exception messages, credentials, or household data, and resets when the plugin instance is replaced. A transport regression covers timeout, recovery, and duplicate/stale close callbacks. This candidate is not installed on the endurance pair.


## December 5 endurance result and alpha.35 deployment

The observer completed its 48-hour deadline at 2026-12-05T00:29:53Z with
576 samples. Of those, 574 reported both panel-ready and state-feed active;
two polls failed at 14:13 and 14:18 UTC on December 4. The host app PID changed
from 818 to 825 across that gap. The panel connection-generation counter rose
from its first measured 34 to 54. These are not 20 confirmed unexpected outages:
connection generations include retries. Cause and exact downtime remain unknown.
The user separately reported several days of use with zero observed issues on
December 5. This is encouraging mixed-use evidence, not proof of uninterrupted
connectivity or completion of the other physical/release gates.

After that run, the CI-built alpha.35 ZIP from commit d5578f0 was installed using
the host remote-admin plugin installer. Its SHA-256 was verified before upload:
`9c94483b24f8995bd9d096727a2577b3c60015697d7e4924ad1f51922b7fa9a8`.
Private pre-update state and layout backups were retained. The post-update host
reported alpha.35 running and panel-ready, and the editor layout matched its
pre-update JSON exactly. No panel firmware was flashed and bedroom was untouched.

The first checks reported transport-reset count 2, then 3, with recovery to a
connected panel. The retained last reason was `Panel disconnected; reconnecting`.
This verifies that diagnostics survive recovery, but does not establish connection
stability or the cause. Investigate these resets before treating alpha.35 as a
validated release candidate. Stable publication and community submission remain open.


## Alpha.36 draft package verification — December 5

The plugin now classifies disconnects with fixed enum values (remote/local close,
socket timeout, TLS/I/O/transport error, binary frame or server ping). Raw error
messages and close-reason payloads are excluded. Build and regression evidence:
[run 47535241313](https://github.com/potseeslc/ks-sidecar/actions/runs/47535241313),
all three jobs passed. The tester runs alpha.36 and reconnected with its exact
pre-update editor layout; subsequent checks reported no reset in this instance.
This is a short post-install observation, not another endurance run.

The first release-packaging attempt failed with Maven HTTP 429. Commit `926c91c`
adds the same dependency cache used by CI; every cached JAR is still checked
against its pinned SHA-256. Four dependency tests passed. The replacement
[release run 47535702103](https://github.com/potseeslc/ks-sidecar/actions/runs/47535702103)
succeeded. Draft `v0.2.0-alpha.36` targets
`926c91ccd12099bef04e45553f29be24cd66e87b` and remains unpublished.

All three draft assets were uploaded by `github-actions[bot]`: plugin ZIP,
checksum and manifest. The downloaded ZIP hash is
`1f371003c906cd117cf2a05ce1a14dc9174e6df73ec3bfdd7bb11d7854578084`;
it matches its checksum and is byte-for-byte identical to the installed CI
artifact from `fec25a1`. The external manifest equals the packaged manifest.
This validates draft packaging, not the host's stable repository-install flow.

### Scope audit

Direct paired transport, plugin-managed menus, voice/music display, optional
screensavers, signed development updates and documented setup have implementation
and test evidence. The user's later six-or-nine-slot visual editor request
supersedes the original six-tile/settings-only proposal; those options remain in
scope. Current evidence does not close clean browser installation/physical pairing,
real interrupted-power recovery, every physical rendering/touch case, production
signing custody, final firmware binary license/provenance or community submission.
The historical first-release scope includes those distribution/recovery gates;
they must not be silently removed to declare this beta complete.
