# KS Sidecar beta development

The `feature/sidecar-pairing` branch develops a plugin-managed companion for the
Guition ESP32-S3-4848S040 (480×480). It is not a completed beta release.
The existing ESPControl conversation transport remains functional as a fallback.

## Current checkpoint — 2026-11-29

Development pair: one Guition 480×480 panel and one tester Echo Dot running
Kiosk Satellite 2026.11.37. The production bedroom installation remains untouched.
The tester now runs plugin **0.2.0-alpha.24** (ba2e0ad) and signed development firmware source **2368ec9**, with a rollback-capable bootloader. Typography and diagnostics remain included.

| Capability | Evidence / remaining acceptance |
| --- | --- |
| Direct TLS pairing and connection | Physically paired; pinned identity and saved credential survived application updates; authenticated reconnection verified. |
| Room pages and switch action | User confirmed six tiles, voice overlay, and Lights off/on with matching state before this combined update. Recheck after update is pending. |
| Clock, local time, night brightness | Native boundary/persistence tests and Android time-zone tests pass; installed, physical check pending. |
| Cached pages after reboot | Fixed-size display-only cache, corrupt-record rejection and no-repeat-write tests pass; installed, physical offline reboot check pending. |
| Dimmable-light detail | Capability-gated slider and power control compiled and installed; actual dimmable-light acceptance pending. |
| Music artwork and controls | Bounded artwork transfer, aspect-preserving decode and fresh capability gates tested; installed, selected-player and hardware playback acceptance pending. |
| Update preservation | Latest signed application update passed signature and healthy-boot verification. Wi-Fi automatically reconnected; certificate fingerprint unchanged; host reports layout applied. |
| Typography | Curly apostrophes/quotes, common dashes, ellipses and nonbreaking spaces render through a presentation-only fallback to bundled glyphs. Other Unicode is preserved but full font coverage is not claimed; physical confirmation pending. |
| Recovery | Signed update, wrong-key rejection, disconnected/stalled-transfer abort and failed-health rollback verified on the tester. Actual power-loss recovery and plugin settings/download path remain untested. |
| Distribution | Standalone browser setup guide and wrong-board/bundle guards tested; clean first-install acceptance, release-download UI acceptance and release packaging remain unfinished. |
| Pilot | Live initial metrics received: 176 KiB internal free, 175 KiB internal low-water mark, 136 KiB largest internal block, 6265 KiB PSRAM free, maximum loop gap 136 ms. These are startup samples, not a soak or load test; loss/restart scenarios and 48-hour mixed-use soak remain required. |

Installed signed development application SHA-256:
`56394481f95d418d32608637394fba07f1e2910e6edee1ea0f7e8be9a2563bea`.
Plugin ZIP SHA-256:
`f2ca1d71e410c9ea783826b9485c912d49d7b438d51af69cc690efcaa9a57a2e`.
Local firmware compilation, typography fallback tests and runtime dispatcher tests passed. These checks do
not establish physical display quality, long-term stability or release readiness.

See [development USB updates](DEVELOPMENT_USB_UPDATE.md) and the latest sections
of [the protocol notes](SIDECAR_PROTOCOL.md) for the tested update route and current
contract. Do not follow the historical bridge setup as standalone installation.

## Alpha.24 tester installation — 2026-11-29

[CI run 46350333193](https://github.com/potseeslc/ks-sidecar/actions/runs/46350333193)
passed plugin, firmware foundation and signed-update-development jobs. The verified
plugin ZIP was installed after an owner-only backup of plugin state. A subsequent
API read reported alpha.24 running, no status error, and the paired panel connected
at protocol 1.1. All saved plugin values matched the pre-install backup exactly.
No firmware was flashed and the bedroom was not changed.

This adds bounded support for selected-player Music Assistant imageproxy artwork.
The tester's music-player selection remains empty; actual artwork fetch, rendering
and playback controls still require acceptance with a selected source. The user
also reported an apostrophe displayed as a square. Common quote fallback tests
pass, but the exact word and display location are still needed to reproduce it;
this report is unresolved, not evidence of a typography fix.

## Host reboot acceptance — 2026-11-29

Rebooted only the USB-identified Game Room tester Dot with alpha.24 installed,
leaving the panel powered. Android's kernel boot ID changed, boot completion was
reported, and Kiosk Satellite started without a manual launch. The observer first
reported the paired panel healthy 25.7 seconds after polling began (not total
reboot latency). Protocol 1.1, running/enabled plugin and unchanged saved values
were confirmed against the private pre-reboot backup. Panel connection count
advanced to six; diagnostic memory remained 174 KiB internal free, 162 KiB minimum,
128 KiB largest block and 6261 KiB PSRAM free. No firmware or bedroom change.

Together with the earlier panel-only reset check, this verifies each device can
reboot while the other stays powered. It does not establish simultaneous cold-start,
actual network-loss behavior or the 48-hour pilot.

## Tester reconnect checks — 2026-11-29

On alpha.16 with b034c97 firmware, three deliberate plugin disable/enable cycles
recovered fresh diagnostic heartbeats in approximately 5–6.4 seconds after enable
(observed by polling, not precise transport latency). All three reported 175 KiB
internal free, 167 KiB internal minimum, 132 KiB largest internal block and 6265
KiB PSRAM free. The connection count advanced from one to four.

A subsequent hardware reset through the USB serial RTS line, without flashing,
reconnected with the same certificate and stored pairing. A fresh boot-local
connection count of one and maximum loop gap of 156 ms confirmed a new runtime.
The host reported the room layout acknowledged and diagnostics current. This does
not visually verify offline pages or prove that no household action executed;
control replay rejection is covered separately by protocol tests. No real network
outage, interrupted firmware update, load test or 48-hour soak is claimed here.

## Historical implementation checkpoints

The entries below describe earlier stages, including limitations subsequently
resolved. They are retained as engineering history, not the current acceptance list.

## Foundation build: 0.2.0-alpha.1

- Adds bounded menu settings: three pages, six tiles each, friendly labels and
  supported HA entity selectors. These settings are saved but **not rendered yet**.
- Keeps entity bindings on the Android host. Future screen messages identify a
  configured tile; they must never supply a service name or arbitrary entity.
- Adds an explicit read-only LAN probe, limited to private IPv4 destinations on
  port 80. It requests `/api/v1/capabilities`; HTTP success proves reachability,
  not identity, pairing, protocol compatibility, or encryption.
- Leaves current voice delivery, coalescing and dry-run behavior in place.

The probe transmits no credentials, conversation or household state. Direct Java
networking operates under Android app permissions, outside the SDK capability
wrappers. This must be disclosed even though no new manifest capability is needed.

## Beta acceptance gates

- Direct authenticated encrypted transport using maintained libraries; no
  anonymous control fallback. Physical pairing and replay/duplicate protection.
- Own firmware UI with plugin-managed pages, friendly controls and unavailable
  state, preserving Wi-Fi through ordinary updates.
- Conversation priority above music, bounded text and reactive activity.
- Selected-player music metadata, artwork and controls without exposing HA tokens.
- Offline/stale UI; no queued actions replay after reconnect.
- Installer/recovery and accurate dependency notices.
- Real tester-host validation plus disconnect/restart and mixed-use soak tests.

Do not label this beta-ready based solely on a successful plugin build or probe.
No production bedroom deployment is part of this development branch.

## Hardware evidence (2026-11-29)

The 0.2.0-alpha.1 artifact built and passed Java behavior tests and Python bridge
tests in GitHub Actions. It installed on the Game Room Echo Dot 2 tester with
Kiosk Satellite 2026.11.37, preserving existing settings. The explicit read-only
probe successfully reached the panel directly from the plugin. Nested Game Room
page settings were accepted. This verifies connectivity/settings only; the new
menu is not yet on the panel and secure transport is not yet implemented.

`SidecarActions` adds a pure, tested action validator for the future authenticated
transport. It binds actions to host-configured tile IDs, checks session/revision
and monotonic sequence, blocks dry-run/offline actions, bounds numeric inputs,
and gates media commands by HA capability bits. It is not connected to live
controls until authenticated transport is implemented. State/features must come
from the host's current HA cache, never from panel-supplied claims.

Media capability source: [Home Assistant constants](https://github.com/home-assistant/core/blob/dev/homeassistant/components/media_player/const.py).

## Room state foundation: 0.2.0-alpha.2

One HA `subscribe_entities` subscription requests only the configured tile entities.
The bounded cache projects a small attribute allowlist and handles added, changed
and removed entities. It does not retain tool data, tokens or unrelated entities.
A remote-admin status tile reports how many configured entities have arrived.
This is read-only; it does not enable the future action dispatcher.

Source: [Home Assistant WebSocket API](https://contributors.home-assistant.io/core/internals/websocket-api/#subscribe-to-entities).

## Pairing work in progress

The standalone firmware now compiles a per-device P-256 identity generator using
ESP-IDF/mbedTLS. It waits for Wi-Fi entropy, stores the key/certificate under a
stable preference key, validates that the pair matches when loaded, and computes
the SHA-256 fingerprint. No private key is compiled into the image. Runtime
persistence still requires real-device testing; no new firmware flash yet.

The plugin's TLS helper separates certificate inspection (handshake only, no
application data) from pinned connections. Trust decisions are scoped to that
connection, never Android's global trust configuration. Physical confirmation,
bearer credential exchange and the operational server are not implemented yet.

The TLS listener foundation exposes only `/identity` on port 8443, using the
panel-generated certificate. It explicitly reports pairing unavailable. There are
no control, credential, firmware-upload or conversation endpoints in this step.
This listener is part of the unflashed standalone image, not the deployed panel.

The pairing policy model has native C++ tests for closed-window rejection, a single
pending claim, physical approval, claim mismatch, expiration, attempt limits,
cancellation and one-time completion. The model is not connected to HTTP or touch
yet. Credential persistence must succeed before calling completion; actual server
handlers must synchronize policy access and enforce request limits.

## Guided pairing implementation (not yet hardware-accepted)

The panel now has Pair, Approve, Cancel and a separately confirmed Forget host
flow. A two-minute window accepts one 256-bit client claim; its SHA-256-derived
request code is displayed for comparison. Approval persists a generated host
credential before the claim can retrieve it once, over pinned TLS. Forget clears
only that credential, not identity or Wi-Fi. Failed/expired completion may require
Forget and a fresh pairing; there is no silent credential recovery path.

The plugin offers Start pairing and Finish pairing settings buttons, shows the
certificate confirmation through the SDK, sends a bounded claim, and saves the
result in a masked secret setting. No conversation/control transport is enabled
by these changes yet. Firmware compilation and hardware flow validation remain
separate gates. Neither endpoint logs claims or credentials.

First hardware migration preserved the test panel's saved Wi-Fi and reached the
new TLS listener. The handshake initially failed: ESPHome's resolved mbedTLS
configuration was client-only despite linking esp_https_server. The component
now explicitly enables server-and-client support, and CI checks the resolved
SDK configuration. This is an example of compilation not proving runtime TLS.
The test panel is temporarily on the pairing-only image; its previous firmware
and native settings backup are retained, with USB recovery verified by MAC.

After enabling TLS server support, the actual panel completed a TLS handshake and
served its identity. The installed 0.2.0-alpha.4 plugin on the tester also completed
certificate inspection and presented the physical fingerprint confirmation. User
photo confirms the 480×480 setup screen renders. Pairing approval is pending; no
operational voice/control messages are being sent over the new transport yet.

### Pairing timeout and responsiveness follow-up

Pairing HTTP replies now leave the UI/policy mutex before writing to the socket,
including rejected requests. Request-code hashing also precedes the pending-state
transition, so a hashing failure cannot leave an uncomparable request on screen.
Physical approval is evaluated at the button-press timestamp, before flash writes.
If a saved credential's delivery expires, the panel explains that recovery requires
**Forget host** and will not silently replace the credential on another Pair tap.

Validation: standalone Guition firmware compiled successfully with ESPHome
2026.11.1; this follow-up is not yet flashed or physically acceptance-tested.

### Android WebSocket transport checkpoint

`PanelConnection` uses Java-WebSocket 1.6.0 on an already-handshaken, pinned
`PanelTls` socket. No bearer header is sent during certificate inspection or before
pin validation. It restricts panel response frames to 4 KiB, sends no application
messages before open, refuses another send while bytes are buffered, and does not
retry automatically. The owner must generation-check callbacks. A failed or closed
instance cannot be reused. The host will need periodic application heartbeats and
panel replies; the transport has a ten-second read timeout.

The class is not yet wired into plugin lifecycle or voice events. Live connection,
reconnect/backoff, protocol hello/capability response, menu and intent round trips
remain unverified. Existing installed alpha behavior is unchanged.

Build/test tooling downloads exact, SHA-256-pinned Maven artifacts for
Java-WebSocket 1.6.0 and SLF4J API/NOP 2.0.13. Their MIT notices are included under
`assets/licenses/`. DEX includes dependency classes and preserves the NOP logger's
service-provider declaration. No household data or credentials are included.

### Direct voice lifecycle (alpha.5)

The plugin now has an opt-in **Standalone Sidecar connection (development)**
setting. It is off by default and **Dry run** prevents it connecting. With direct
mode selected, a valid private address, pin and secret credential are required;
invalid credentials never fall back to the legacy ESPHome bridge. Save settings
after guided pairing so the runtime reloads the stored credentials.

The controller waits for a matching protocol-1, 480×480 greeting with `voice`
capability, checks the session and increasing reply sequence, sends a heartbeat
every three seconds, and closes on ten seconds without a reply. Connection setup
has a twelve-second deadline; reconnection backs off from one to thirty seconds.
Settings changes and plugin stop cancel the previous generation. Voice turns that
started before the current greeting are suppressed rather than replayed. Current
text is coalesced; speech levels, music acquisition, menus and actions are still
pending. No household service calls are added by direct mode.

JSON uses Gson 2.11.0's strict streaming reader/writer with a 4 KiB reply bound,
duplicate field detection and explicit scalar types. Its hash and Apache license
are included with the existing locked dependencies. This checkpoint is not yet
installed on the tester or physically accepted.

Voice serialization also enforces the 20 KiB limit after JSON escaping. In the
unusual case that escaping expands an answer past that limit, the answer is
shortened at a Unicode codepoint boundary. This avoids repeatedly retrying a frame
that can never fit; commands and speaker labels retain their normal bounds.

## Signed bootstrap hardware checkpoint

The tester received the signed candidate in inactive app1, then a verified rollback
bootloader and a single NEW selection record. NVS, partition table, app0 and its
selection record were preserved. The first attempt returned to app0 with app1
ABORTED after an additional reset visible in the serial capture; opening the
monitor may have caused it. This demonstrates fallback, but is not a controlled
health-deadline or power-loss test.

On the second activation, no serial monitor was opened during the health window.
Seven network samples over roughly 90 seconds remained connected. A subsequent
ROM read verified both selection CRCs and app1 sequence4 VALID, while recovery
app0 sequence3 remained VALID. Wi-Fi, certificate and pairing survived. Alpha17
was then installed with its artifact checksum verified and reconnected without
errors. Private development signing material was used; this is not a public
release or a finalized publisher-key policy. OTA transfer/signature-rejection,
controlled failed-health rollback, interrupted transfer/power loss and clean
first-install acceptance are still pending.

## First wireless failure tests

On signed firmware f8f6e7d, a certificate-pinned test client authenticated with the
existing tester pairing and negotiated the update protocol. Closing after one
4096-byte chunk, without finish/reboot, left the running application valid and
allowed the normal alpha17 plugin to reconnect.

A complete 1,380,352-byte application signed by a different development key was
then transferred. The receiver rejected `update_finish` with `failed`; no reboot
was sent. A fresh authenticated heartbeat still reported the original ELF digest
`1a74d87378a2321b6fba2940f868b9b2672f4664abf423d6c80e21076c4050e7` and
`valid`. The normal plugin reconnected and reapplied its layout. These OTA tests
write the inactive slot, so the original unsigned app0 is now a private USB
recovery artifact, **not an intact on-device rollback image**. Running signed app1
remains valid. A successful update will establish a second signed application.

This verifies disconnect abort and wrong-key rejection on the receiver; it does
not yet validate the plugin's release-download/settings path, actual power loss,
idle-transfer timeout, or controlled boot-health rollback. After the tests,
internal free memory was174KiB, minimum147KiB, largest block128KiB; max observed
loop gap279ms. This is a short test, not a soak result.

## Correct-key wireless receiver update

The pinned test client transferred the complete correctly signed application,
received `verified`, requested reboot and received `rebooting`. The normal plugin
then reconnected and restored the layout. Seven samples over about90seconds stayed
connected; free internal memory settled at174KiB, minimum162KiB, largest128KiB,
PSRAM6261KiB and max loop gap140ms.

A fresh authenticated heartbeat reported the expected ELF digest and `valid`.
An independent ROM read then verified both selection CRCs: app0 sequence5 VALID
and app1 sequence4 VALID. This proves the wireless transfer, slot switch and
postboot health confirmation. Both slots now contain valid signed development
firmware, restoring an on-device rollback candidate. Certificate/pairing remained
unchanged. This test used the private protocol harness, **not the plugin settings
release-download workflow**. Controlled failed-health rollback and the remaining
beta gates are still open.


## Controlled boot-health rollback

With app0 sequence5 VALID as the recovery image, app1 was selected as sequence6
NEW. The normal host plugin was disabled for the entire 330-second observation.
Only unauthenticated identity reads were used; no serial monitor or authenticated
host heartbeat could satisfy or interfere with the pending-boot health gate.
After the five-minute deadline, an independent ROM read showed sequence5 VALID
and sequence6 INVALID, with both selection CRCs valid. A fresh authenticated
heartbeat then confirmed the expected application ELF and a valid boot state.
The normal plugin was re-enabled and the saved certificate identity was unchanged.

This verifies a failed-health rollback on the tester. It does not verify a power
cut, browser installation or the public release-download workflow. The rejected
slot remains INVALID until a later successful update. The healthy app0 and the
private USB recovery image remain available. No Wi-Fi, pairing or bedroom settings
were changed.


## Stalled-transfer recovery

A test client started an update, sent one 4096-byte chunk, then kept the
connection alive with heartbeats every two seconds without sending more firmware.
The receiver closed the connection after 15.2 seconds, matching its 15-second
transfer idle deadline. A fresh authenticated connection reported the same valid
application and accepted a new update plus its first chunk. That test connection
was then closed without finishing or rebooting, and the normal plugin re-enabled.

The first test harness incorrectly expected a failed reply instead of the runtime's
intentional connection close; after checking the runtime policy, the timing test
was corrected. This is transfer-idle recovery, not an actual power interruption.


## Local discovery on the tester Dot

Signed firmware 0fd2d8e advertised `_ks-sidecar._tcp.local.` and completed its
normal boot-health gate. A fresh authenticated heartbeat confirmed ELF
`a82ce8e638df22e82ebbdf93aaaa07f72ecd5326004f9bf541f8a3c6b86c4e4d`
and valid boot state. Plugin alpha.18 from a5411ce passed the Android build and
behavior tests and was installed on the tester. Its Find panels settings action
found the actual Guition panel and published its private IPv4 address to the
selector. Existing pairing and the manual address remained unchanged; discovery
did not authorize or redirect the connection.

This verifies JmDNS discovery on this Echo Dot/network without a private Android
context or multicast-lock API. Other networks can filter multicast; manual IP
entry remains the supported fallback. This does not establish clean first-install
or new-user pairing acceptance.

A canceled picker-refresh run left the previous choice revision unchanged. After
cleanup, another picker refresh found the panel successfully. Neither test wrote
pairing settings or issued household controls.


## Settings organization checkpoint

Alpha.19 from e13147a passed its plugin build/behavior job and was installed on
the tester. Kiosk accepted the grouped schema and visibility conditions. Every
previously saved setting compared equal before/after installation; the paired
panel reconnected without errors. Pairing details are hidden behind an Advanced
toggle and legacy action fields are conditional on legacy mode. Normal page
editing retains the searchable Home Assistant entity picker. Visual layout on
the rendered settings page and automatic room presets are not yet accepted.

Discovery cancellation has been tested, but complete library-thread shutdown
before plugin stop returns remains an open release check. The JmDNS library has
its own cleanup waits; the settings timeout does not prove a hard resource-cleanup
bound. Do not infer release readiness from successful address discovery.


## Discovery shutdown acceptance (supersedes alpha.19 gap)

Alpha.20 replaces the JmDNS service with a dnsjava wire codec and a directly owned
UDP socket. The packaged DEX contains the new codec and no JmDNS classes; the
corresponding BSD license is included. The Android plugin build and behavior tests
passed, including malformed/incompatible DNS replies, split response records,
canceled setup runs and worker termination.

On the actual tester Dot, the new implementation found the Guition panel. Three
subsequent scans were interrupted by disabling the plugin while the scan was
active. Android's thread listing confirmed no discovery threads remained after
each disable (observed command/check latency0.24,0.26 and0.27seconds). The plugin
was re-enabled after every trial; all saved values remained equal and the paired
panel reconnected. This closes the observed JmDNS shutdown gap on the tester;
it does not replace long-duration or other-platform testing.


## Room preset acceptance

Alpha.21 adds explicit-target Room overview and Lights and scenes templates.
The builder appends a page, omits empty fields, rejects unsupported/duplicate
entities, observes the three-page limit, and never changes device states.
Confirmation is invalidated by settings edits, cancellation, expiry or an active
firmware upload. Unit tests cover these boundaries and ensure only the pages
setting is written.

The Android plugin build and behavior job passed. On the tester, the settings
API showed the confirmation before any page change. Accepting it appended exactly
one temporary page while all existing pages compared equal. The panel reconnected
with the updated layout. Canceling a second proposal added nothing. The original
pages and preset selections were restored afterward; all saved values compared
equal to the pre-test baseline. This validates the settings workflow and live
configuration application, not a visual review of the rendered builder or every
preset/device combination. No household control actions were issued.


## Protocol compatibility acceptance (alpha.22)

Commit `2368ec9` passed all three CI jobs (run `46347494295`): plugin behavior,
base firmware, and signed-development firmware. The alpha.22 plugin installed on
the Game Room tester connected to the previous `0fd2d8e` firmware using protocol
1.0. All saved plugin values compared equal to the pre-update backup.

The signed-development panel application from `2368ec9` was then transferred
through the authenticated test harness. Native signature validation and reboot
were acknowledged. The normal plugin reconnected using protocol 1.1. Six readings
over 90 seconds showed 174 KiB internal free, minimum 162 KiB, largest block
128 KiB, roughly 6261 KiB PSRAM free, and maximum observed loop gap 143 ms.
A subsequent authenticated inspection using a legacy hello without `minor`
confirmed the expected new ELF and `valid` boot state. The normal plugin was
re-enabled and reconnected after inspection. This tests both upgrade directions;
it does not substitute for the release-download UI or a long-duration soak.

Artifact SHA-256 values:
- Plugin ZIP: `1f6a00ee01945ba80e071e2890e0345cae78033a557993e5379fd7f6cb6accf5`
- Signed development app: `56394481f95d418d32608637394fba07f1e2910e6edee1ea0f7e8be9a2563bea`
- Running ELF identity: `44405992510b3ed0246c1066ca1609ec3837b0129a3197b5f92d2ec4c81c7f46`

Wi-Fi, the TLS identity, pairing, and room settings survived. Bedroom equipment
was not changed. No unsigned image was installed and no hardware eFuses changed.


## Idle voice overlays (alpha.23)

The published Kiosk plugin contract permits visible previews and announcements
while voice state is idle. Alpha.23 opens a new empty turn when a full/docked
overlay appears from hidden, preserves the turn on repeated visibility events,
and clears it on dismissal. Late processing/responding events cannot reopen a
dismissed overlay. Behavior tests pass; the tester installed alpha.23, preserved
all saved plugin values, and reconnected using protocol 1.1. Actual visible
preview/announcement acceptance remains pending.

The documented voice-text payload has no utterance-bound speaker identity.
Speaker/color fields remain empty; face recognition is not treated as voice
identification and no additional camera/face permission is requested.

## Actual host Wi-Fi outage — alpha.24

On 2026-11-29, USB control disabled Wi-Fi on the Game Room tester for 25 seconds
while the panel remained powered. No WLAN IPv4 address was present during the
outage. After USB re-enabled Wi-Fi, the host reported a paired protocol 1.1
connection in 8.6 seconds, with all saved plugin values unchanged. Diagnostics:
175 KiB internal free, 162 KiB minimum, 128 KiB largest block, 6260 KiB PSRAM free,
connection count eight, maximum loop gap 185 ms. No credentials were rewritten.

An initial test aborted after three seconds because removing wlan0 returned an
expected nonzero status to a strict helper; its finally block restored Wi-Fi. The
25-second test above then completed normally. This verifies transport recovery
after a real host-side outage, not the panel's offline appearance, touch rejection
on hardware, router failure, HA outage or simultaneous cold-start. No household
actions were requested during either test.
