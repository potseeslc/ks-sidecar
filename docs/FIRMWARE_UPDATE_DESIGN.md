# Firmware update design — implementation in progress

Use Espressif's RSA-3072/PSS application signature format and verification, not a
new signature scheme. Updates travel through the paired, pinned TLS connection.
An authenticated host may request an update, but authentication alone must never
make an unsigned or incorrectly signed image installable.

> Historical implementation checkpoints follow. The tester now has signed updates
> and rollback; see [current release gates](RELEASE_CHECKLIST.md) and
> [signing/recovery procedure](SIGNING_AND_RECOVERY.md). Unfinished statements below
> describe their original checkpoint, not current deployment.

## Verified stack constraints

The pinned build is ESPHome 2026.11.1 with ESP-IDF 5.5.6. Current deployed firmware
has neither signed application verification nor bootloader rollback enabled.
Its partition table already has two application slots, each 0x6f0000 bytes.
Application-only USB updates do not replace the bootloader.

IDF supports signed application verification without hardware Secure Boot. In
that mode, its update verifier trusts the first signature block of the running
application. The initial application must therefore be signed too. An unsigned
image compiled to require signatures can abort at startup. No hardware Secure
Boot, flash encryption, eFuse anti-rollback or irreversible fuse changes are part
of this development plan.

Rollback requires a rollback-capable bootloader and application confirmation.
The current ESPHome HAL immediately confirms the image unless USE_OTA_ROLLBACK
is set. Its supported rollback setting also requires OTA and safe_mode; bypassing
that validation with one SDK flag would give misleading protection. The updater
must verify this complete configuration and its health-confirmation behavior.

## Implementation sequence

1. Sign and verify application artifacts using espsecure, keeping private signing
   keys outside the repository. `tools/sign_firmware.py` is this first step.
2. Add an isolated recovery-capable firmware profile and a custom OTA platform
   using the maintained ESPHome/IDF application-update backend. No generic LAN
   upload server, bootloader OTA or partition-table OTA is exposed.
3. Accept only one bounded update over the current authenticated session. Bind
   image size, board/protocol compatibility, digest and transfer offsets to that
   session; reject replay, concurrent updates and overlong/stalled transfers.
4. Write only the inactive application partition. Verify signature and image
   integrity before selecting it for boot. Abort on connection loss or failure;
   never overwrite the running slot, Wi-Fi, pairing or cached settings.
5. Bootstrap the tester's signed application and compatible bootloader through
   a documented USB migration, preserving settings and the verified rollback
   image. Do not deploy an unsigned signing-required build.
6. Test invalid signatures, incorrect keys, truncation, disconnect/power loss,
   failed first boot, healthy confirmation, settings preservation and USB recovery.
7. Add plugin update discovery, explicit installation action, progress and result
   reporting. Publish only compatible, signed, checksum/provenance-bearing bundles.

A publisher key and its backup/rotation policy must be established before public
release. Test keys are disposable and never become release trust anchors. A
signed binary alone does not prove transport, rollback or release readiness.

## Sources

- [IDF 5.5: signed verification without hardware Secure Boot](https://docs.espressif.com/projects/esp-idf/en/v5.5/esp32s3/security/secure-boot-v2.html#signed-app-verification-without-hardware-secure-boot)
- [IDF 5.5: OTA and rollback](https://docs.espressif.com/projects/esp-idf/en/v5.5/esp32s3/api-reference/system/ota.html)
- Pinned ESPHome source: `components/esp32/hal.cpp`, `components/esp32/__init__.py`,
  `components/safe_mode/safe_mode.cpp`, and `components/ota/ota_backend_esp_idf.*`.
- Local resolved sdkconfig and `firmware/partitions.csv` confirm the current build.

## Transfer-policy implementation checkpoint

`sidecar_runtime/update_transfer.h` now bounds one application upload to the exact
board and protocol, a 32-hex-character authenticated session, a 64-hex-character
SHA256, and an application-slot-sized, 4096-byte-aligned signed image. It accepts
sequential 4096-byte chunks only, aborts on malformed offsets/lengths, backend
failure, disconnect, 15 seconds without progress, or a ten-minute total deadline.
A completed commit cannot be reused for another update before reboot. It stores
only counters and identifiers, not a full firmware image.

The `UpdateSink` adapter contract requires the inactive application partition,
streaming digest comparison, native signature validation, and boot selection only
after successful verification. The policy deliberately does not substitute a hash
for a signature. Its native tests use a fake sink to cover sequencing and failure
paths; they are not evidence of working flash verification or power-loss recovery.
The native adapter, authenticated upload messages, recovery build profile, host
progress UI and real update tests remain unfinished. This header is not wired to
the running firmware and adds no upload endpoint.

## Native adapter and isolated profile checkpoint

`sidecar_update/ota/native_update.*` wraps ESPHome's IDF application OTA backend.
It bounds writes, checks the incoming application header/project, hashes the exact
received bytes, compares SHA256 before backend finalization, and relies on IDF's
native signature verification before boot selection. Compile-time guards require
signed-on-update verification and application-controlled rollback, and reject
hardware Secure Boot or partition-table/bootloader OTA configurations.

`guition-480-update-dev.yaml` compiles separately from the working tester profile.
Its resolved configuration enables signed application verification and rollback,
disables automatic healthy confirmation on shutdown, and currently uses a ten-minute
SafeMode confirmation timer. That timer is not the final health policy. Explicit
runtime health confirmation, authenticated transfer routing, progress, signed USB
bootstrap, and failure/power-loss tests are still required before installation.
No upload handler is registered and this profile has not been flashed.

**Never flash its unsigned output.** Native single-key verification requires a
signed initial application. The current browser staging tool rejects this profile;
CI compiles it without publishing artifacts. A signing key and verified bootstrap
bundle must be established before a tester migration. Hardware eFuses are not used.

Local compilation passed with the pinned ESPHome/IDF stack. Native-adapter host
tests exercise actual adapter code with real SHA256 and a fake flash backend:
digest mismatch cannot reach signature finalization, rejected signature cannot
select boot, incomplete/wrong-project input is rejected, and a successful commit
blocks another update. These tests do not simulate flash hardware or establish
real signature/rollback/power-loss behavior.

## Pending-image health policy

The development profile now creates `BootHealth` alongside the native updater.
Only images in IDF's PENDING_VERIFY state use the custom confirmation gate. The
ordinary SafeMode timer is disabled for them; inability to read the running image
state also leaves that timer disabled and reports failure. Already-valid images
retain ordinary SafeMode behavior.

A pending image must receive a valid room configuration, persist/apply its layout,
and maintain its authenticated host session with valid frames less than ten
seconds old for sixty continuous seconds. A gap greater than two seconds between
health observations restarts that interval. Disconnect/staleness also resets it.
The five-minute deadline requests native rollback; confirmation failure does not
fall through to success. If rollback itself is unavailable, the component reports
failure and the application remains unconfirmed for USB recovery.

This intentionally requires the updating host to remain available. An offline host
can cause a pending update to roll back even if its local clock still works. The
policy checks usable transport/layout, not every tile action or voice response.
Normal already-valid firmware does not roll back because a host goes offline.

Boundary tests cover continuous health, stale/unconfigured runtime, interruption,
long scheduling gap, backwards clock, deadline precedence and terminal decisions.
The isolated profile compiled with this component; real pending boot confirmation
and rollback remain untested. No signed profile has been installed.

## Authenticated receiver checkpoint

The development OTA component now attaches its sink to SidecarRuntime. Only that
profile advertises `signed_ota`; it routes bounded `update_*` messages after the
normal authenticated hello and layout setup. Partial work aborts on connection
loss, bad frames or deadlines; ordinary controls are suspended during the upload.
The native adapter schedules a single safe reboot only after verified commit and
an explicit reboot request. See the protocol document for wire fields.

This replaces the earlier no-handler checkpoint, but does not make the firmware
ready to install: the host upload implementation, signed initial application and
rollback-capable USB migration bundle, plus real update/failure tests are pending.

### Host transport checkpoint

The development `DirectSidecar.startUpdate` entry point now checks negotiated
`signed_ota`, confirmed layout, idle intent handling, and absence of an unresolved
update. It delegates bounded stop-and-wait sequencing to `FirmwareUpload`.
Normal voice, states, artwork, clock, and control traffic pause on the uploading
connection; heartbeats continue. A timeout or invalid acknowledgement closes the
connection, aborting a partial receiver transfer. Reconnection does not replay it.

A reboot acknowledgement remains **boot verification pending**, including after
reconnection. Normal traffic resumes on the new connection so the panel's health
gate can run. This checkpoint does not yet identify/verify the booted application,
provide a release picker, or expose the upload entry point in the plugin UI.
It must not be presented as a finished remote update feature.

The host upload state machine now extracts the expected ELF SHA-256 from the
signed image's ESP-IDF application descriptor (image offset 176, 32 bytes).
Post-reboot verification requires that exact digest and an explicit `valid` boot
state; `pending`/`unknown` remain unverified. A different digest reports a possible
rollback. Six minutes without verification reports a timeout, not success.
The boot-observation method is not yet connected to authenticated panel telemetry;
this is a tested state-machine checkpoint, not a working installation verifier.

### Authenticated boot telemetry checkpoint

Hosts can request `boot_identity` in hello. Signed-update firmware then includes
`elf_sha256` and `boot_state` (`pending`, `valid`, or `unknown`) in authenticated
heartbeat replies. Older hosts receive the unchanged heartbeat shape. Identity
comes from the running application's IDF descriptor; health confirmation updates
the reported state only after IDF accepts the application's health gate.

The host consumes evidence only on a new connection after the update's reboot
acknowledgement and after room-layout confirmation. Reports from the uploading
connection cannot complete an update. The six-minute verification deadline also
runs while disconnected. Tests cover protocol opt-in/reset, old-connection and
pre-layout evidence rejection, and matching valid identity. Real signed bootstrap,
rollback and interrupted-update hardware acceptance remain required.

### Release metadata input

`FirmwareRelease` validates the bounded JSON emitted by `tools/sign_firmware.py`:
exact schema/kind/board/signing scheme, aligned application size, SHA-256 fields,
and no duplicate or unknown fields. Downloaded bytes must match both size and
hash before entering the uploader. The metadata's key fingerprint is descriptive;
it does not establish trust. The panel's native signature verification against its
installed trust anchor remains authoritative. A release downloader and settings
workflow are still required; no public signed release is available yet.

### Release downloader checkpoint

`FirmwareSource` fetches only the fixed `guition-480.signed.bin` and `.bin.json`
assets beneath a validated version tag in `potseeslc/ks-sidecar`. HTTPS redirects
are limited to GitHub's release-assets host, with no credentials forwarded. It
limits metadata to 4 KiB, firmware to the declared slot-bounded size, total work
to a 30-second checked deadline with 3-second network timeouts, and redirects to
two hops. Cancellation disconnects the active request. Exact size/hash validation
precedes returning a candidate. Native signature verification is still required.
Tests use mock HTTP responses; these asset names are the intended release contract,
not a claim that a signed public release has been published. Settings UI wiring
and actual release download acceptance are pending.

### Settings workflow checkpoint

The development manifest exposes a firmware release tag and **Download and review**
button. `FirmwareSetup` downloads off the plugin callback thread, shows version,
size and hash for confirmation, then delegates to the paired transport. It reports
progress at least every three seconds and reports success only for VERIFIED.
Stale run confirmations and confirmations older than two minutes cannot install.
Settings changes/plugin shutdown discard downloads and close their worker.

Canceling before installation discards the candidate. Canceling during BEGIN or
CHUNKS disconnects the partial transfer. Once FINISH starts, commit may already
have occurred, so canceling the UI stops that settings run but the transport
continues reboot/health verification; status remains visible on the plugin. This
is not a rollback command. No public signed release has been published, and the
installed tester lacks signed-update support, so it must reject this workflow
until the separately tested USB bootstrap is complete.
