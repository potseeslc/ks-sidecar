# Sidecar protocol 1 — draft contract

This contract guides implementation. It is not a claim that the prototype's
HTTP probe is a secure or production transport.

## Trust and pairing

Use TLS 1.2+ with a unique persistent device key/certificate generated on the
panel, and certificate pinning on Android. No shared certificate/key in firmware.
The plugin connects to a private LAN address; discovery is only a hint.

Initial pairing requires the owner to open pairing on the physical panel. The
plugin shows the candidate certificate fingerprint and the panel shows the same
fingerprint; the owner must compare before confirming. Store the complete
SHA-256 certificate pin, never trust a changing certificate automatically. A
bounded physical confirmation on the panel authorizes one pending client claim.
Return a newly generated 256-bit bearer credential only over that pinned TLS
connection. Store it as a secret plugin setting and in panel private preferences.
Reject all operational messages until authenticated. Pairing expires after two
minutes and has a bounded attempt rate. Exactly one host is paired in v1.

Implementation must specify and test claim binding, cancellation, rate limiting,
credential persistence, and replay resistance before this is considered complete.
Reset/unpair clears the host credential, closes the session, and requires physical
pairing again; it must not erase Wi-Fi. Certificate rotation requires re-pairing.
A certificate pin or bearer token is not a firmware signature; OTA uses a separate
release verification key and must reject unsigned/incompatible updates.

## Session and envelopes

After TLS/authentication, negotiate protocol major 1. Unsupported major versions
fail visibly. Host generates a new random session ID per connection. Configuration
has a monotonically increasing revision for that session. JSON envelopes contain
`type`, `session`, `sequence`, and applicable `revision`. Sequence numbers are
nonnegative integers <= 2^53-1 and strictly increase per sender. Reconnect never
replays commands or a previous voice turn. Host sends a fresh config/state snapshot.

Candidate carrier is WebSocket over TLS; a single reader and writer, bounded
buffers, no unbounded queue. Prototype HTTP GET is not reused for operational data.

| Message | Direction | Limit / purpose |
| --- | --- | --- |
| hello | both | protocol version and explicit capabilities |
| config | host → panel | 3 pages × 6 tiles, labels 32 codepoints, <=16 KiB |
| state | host → panel | configured tile IDs, friendly value, availability |
| voice | host → panel | turn ID, phase, command <=512 and answer <=4000 codepoints |
| level | host → panel | finite 0..1, <=8 Hz, decays locally |
| music | host → panel | selected player metadata, bounded control capabilities |
| artwork | host → panel | separately bounded binary transfer, aspect-preserving decode |
| intent | panel → host | configured tile ID, allowlisted action, optional bounded value |
| result | host → panel | matching intent sequence; accepted/failed/unavailable |
| heartbeat | both | detect stale connection within 10 seconds |

Final artwork byte/pixel budget is gated on measured PSRAM/internal heap. Do not
accept arbitrary URLs, HTML, JavaScript, entity names or service names from panel
intents. No raw microphone audio, tool output or HA credentials cross this link.
Reject oversized frames before allocating their declared payload size.

## Minor-version negotiation (alpha.22)

`protocol` remains the integer major version, currently 1. New hosts offer
`minor: 1` in `hello`. New firmware returns the smaller of its supported minor
and the host offer (integer 0–255). A host that omits `minor` receives a reply
without it; a new host interprets an omitted reply minor as 0. This preserves
older hosts with strict unknown-field parsing and older firmware that ignores
additional hello fields.

The host rejects a different major or a returned minor above its offer before
sending configuration or voice data. Malformed minor values are rejected.
The host status shows the selected version while connected. Minor 1 introduces
negotiation only: individual features still require explicit capabilities and
current device state. It grants no additional control authority. Signed-update
metadata and discovery continue to advertise the major version only.

Native runtime tests cover absent, zero, supported, newer, and malformed offers;
transport tests cover legacy replies and disconnect-before-send on incompatible
replies. Actual alpha.22 mixed-version acceptance is recorded in `SIDECAR_BETA.md`.

## Controls

`SidecarActions` resolves tile IDs against the host's current configuration. State,
availability and supported features come from the host's HA cache, never the
panel. Snapshot age must be bounded by the runtime. An intent is consumed even if
rejected, preventing a later retransmission from becoming a surprising action.
Explicit on/off replaces blind toggling. No action is queued while offline and no
automatic retries occur after a possibly successful service call.

The current validator is a pure component; it does not call HA or open a network
listener. Authenticated transport integration and state freshness are still needed.

## Rendering priorities

Conversation > user interaction > playing music > clock. An explicit dismiss
suppresses the current turn until a new turn starts. Album-art updates never
change the active conversation layer. On disconnect retain local clock/navigation,
mark state stale, disable remote controls and expire voice overlay. Cache layout
only on configuration revision changes, never on levels or ordinary state updates.

## WSS carrier implementation checkpoint

The firmware now registers `wss://<panel>:8443/sidecar`. The client must first
validate the stored certificate pin, then send `Authorization: Bearer <credential>`
in the upgrade request. ESP-IDF's pre-handshake callback checks the full credential
before returning HTTP 101. Only one connection is admitted; no token is sent in a
URL, subprotocol, log or panel text. Physical Forget invalidates the inbox and
requests socket closure. A closing connection retains its slot until cleanup, so
an asynchronous close cannot accidentally close a newly reused socket descriptor.

Current receive limits: complete text frames only, 20 KiB per frame, four queued
frames and 32 KiB total queued payload. Queue overflow closes the connection,
rather than silently dropping state transitions. Fragmented and binary frames are
currently rejected; the artwork transfer protocol remains unfinished. Ping/Pong
payloads are limited to 125 bytes. Ten seconds without an incoming frame invalidates
the connection and clears queued data. Each connection has a local generation;
consumers must discard frames belonging to an invalidated generation.

The inbox and native tests are implemented, but no operational JSON envelope is
yet dispatched to the renderer. The plugin WSS client, envelope validation,
main-thread renderer handoff, outbound intents/results and physical acceptance
are outstanding. This checkpoint must not be described as a functioning companion
connection or as a completed security review.

Implementation references: ESP-IDF 5.5.6 `esp_http_server.h`, `httpd_uri.c` and
`httpd_ws.c` in its [HTTP server component](https://github.com/espressif/esp-idf/tree/v5.5.6/components/esp_http_server).

## Main-thread dispatcher checkpoint

The receive inbox now feeds `sidecar_runtime`, which processes at most one message
per main-loop pass. This supersedes the preceding checkpoint's “no operational
JSON envelope is yet dispatched” limitation for voice/music only. Before cJSON
parses a message, the runtime enforces UTF-8 validity, maximum nesting of 16,
bounded structural complexity and no decoded NUL strings. It rejects duplicate
object keys, including keys that become duplicates after JSON unescaping.

Currently implemented envelopes:

- `hello`: `protocol: 1`, a 32-character lowercase hexadecimal `session`, and an
  integer `sequence` in 0..2^53-1. Exactly one hello per connection.
- `heartbeat`: the same session and a strictly increasing sequence.
- `voice`: session/sequence plus `turn` (nonempty, <=128 UTF-8 bytes), `speaker`
  (<=32 codepoints), `command` (<=512), `answer` (<=4000), and boolean `active`.
  This initial renderer uses active/inactive; richer phase/level presentation is
  still pending.
- `music`: session/sequence plus `title` and `artist` (<=128 codepoints each) and
  boolean `playing`. Artwork and playback controls remain pending.

Invalid messages close the connection and clear transient presentation. A new
connection must send a new greeting; queued frames from previous generations are
never applied. Config/state and all other message types are currently rejected,
not silently ignored. The server greeting/capabilities response, Android client,
menu configuration, outbound actions and physical acceptance are unfinished.

Native dispatcher tests compile the real runtime with test-only server/display
stubs and the exact cJSON source used by the firmware build. These establish
parsing and dispatch behavior, not live socket timing or visual acceptance.

## Replies and liveness

The panel now replies to a valid hello using the same session and its own sequence
starting at zero. It reports `protocol: 1`, `width: 480`, `height: 480`, and only
`capabilities: ["voice", "music_text"]`. Heartbeat requests receive heartbeat
replies with an increasing panel sequence. The Android controller must wait for
this greeting before publishing data, and must not infer unadvertised features.

Replies are queued (maximum four, 4 KiB each, 16 KiB queued total). One HTTP-task
work callback sends one reply at a time; a separate in-flight reply adds at most
4 KiB. Socket writes take place outside the screen mutex and outside the LVGL
thread. Revocation/disconnect clears unsent replies. Queued replies carry the
connection generation and are never sent to another connection. Failed writes
close the current connection. A full reply queue makes the dispatcher reject the
session rather than acknowledging state it cannot report.

Native runtime tests now check the greeting's limited capabilities, independent
reply sequence, heartbeat response and failure when the output is unavailable.
Local firmware compilation passes; physical two-way acceptance is still pending.

## Room configuration and full state snapshots (alpha.6)

The panel now advertises `menus` and `states` in addition to the preceding
capabilities. The plugin sends config once per new session, before room states.
Its current configuration revision is 1; editing settings starts a new session.
The firmware requires later config revisions within a session to increase.

`config` contains `revision` and `pages`, with at most three pages of six tiles.
Pages have `id` (`p0`..`p2`), `title` (32 codepoints), and `tiles`. Each tile has
`id` (`p0t0` etc.), `label` (32 codepoints), and `kind` from `toggle`, `action`,
`media`, `status`. IDs must match their positions; entity/service IDs are not sent.
Configuration is limited to 16 KiB after serialization.

`state` contains matching `revision` and a full `tiles` array. Each entry has `id`,
`value` (32 codepoints), boolean `available`, and boolean `active`. The snapshot
must contain exactly the configured tile IDs, once each. Validation completes
before any mutation. Inactive/unavailable state cannot illuminate an active tile.
The host coalesces identical snapshots and formats friendly values from its
filtered HA cache; a lost HA subscription yields unavailable tiles.

The renderer caches up to three pages in RAM and provides previous/next navigation
and a Room controls entry on the clock/setup page. Local cached pages can be
browsed while disconnected, with values marked offline. Remote tile actions remain
disabled. No layout persistence across power loss, action dispatch, or physical
visual acceptance is claimed by this checkpoint.

## Speech activity (alpha.7)

The panel advertises `levels`. A `level` message carries session/sequence, the
current voice `turn`, and a finite numeric `value` in 0..1. The host sends it only
after voice content, only for a turn that began after the current handshake, and
only when speech-level forwarding is enabled. Updates are limited to eight per
second and take lower priority than heartbeat, config, voice text and state changes.
No audio samples or recording cross the link.

The display accepts levels only for the visible, undismissed current turn. It
resets on a new turn, inactive voice, or disconnect. After 250 ms without a sample,
the target decays to zero over 500 ms; a short local interpolation smooths the
four-color bar. This is an activity indicator based on Kiosk's level events, not an
audio waveform. Native tests cover nonfinite/out-of-range rejection, rate boundary,
decay and reset; physical animation acceptance is still pending.

### Targeted action execution checkpoint

The direct plugin path now claims one authenticated pending intent, then opens a
short-lived `subscribe_entities` subscription for only its configured entity.
Only the initial full snapshot can authorize the call; subscription diffs and
missing/unknown/unavailable state cannot. The subscription is removed before
submission. The action allowlist resolves the entity and service on the host.
A five-second connection-bound lease is checked again immediately before
submission. Configuration change, stop, disconnect or expiry invalidates it.
There are no service retries. `accepted` means HA accepted the service call, not
that the physical device reached the requested state; ordinary state snapshots
remain authoritative. Firmware touch emission/results are still being wired and
this checkpoint is not physical control acceptance.

### Artwork raster prototype

The Android-side prototype decodes at most1MiB of JPEG/PNG/WebP, rejects dimensions
outside1..4096, samples before pixel decoding to at most512×512, and aspect-fits
onto an opaque240×240 canvas. It emits115200bytes of little-endianRGB565. Wide and
portrait artwork is padded rather than stretched or cropped. This is a proposed
transfer budget, not yet a hardware-certified memory limit. Bitmap buffers are
recycled even on failure. Pure tests cover fit geometry, sample bounds and exact
RGB565 colors; Android decode behavior still requires runtime verification.
Transport/reassembly, PSRAM measurement and LVGL image lifetime are outstanding.

### Artwork framing prototype

`art_begin` declares a lowercase SHA256 id, `rgb565le`,240×240. `art_chunk`
contains the same id, an exact sequential byte offset, and lowercase hex data.
Decoded chunks are8192bytes except the final512bytes. The resulting JSON frame
stays below20KiB. `art_end` names the same id. Total raster is115200bytes.
Hex encoding deliberately fits the existing authenticated text-frame parser;
no new unauthenticated download endpoint is introduced.

The non-owning receiver writes only into a caller-provided exact-size staging
buffer, validates a whole chunk before copying, rejects duplicate/out-of-order
or stale-id chunks, and expires after15seconds. Its completion flag does NOT
verify content integrity: the runtime must verify the full SHA256 before handing
a completed image to LVGL. Disconnect and track changes must clear the staging
transfer. Renderer/connection integration and PSRAM allocation remain pending.

### Host artwork sender checkpoint

The host now loads the selected player's bounded HA proxy image on a dedicated
single worker. It keeps one active download and one latest request; track changes
clear the old cover immediately and invalidate stale completions. Failures retain
the placeholder, with at most three attempts separated by 30 seconds. Stop clears
the result and prevents subsequent publication. Source URLs remain on Android.

`music.art_id` identifies the expected RGB565 image (empty means placeholder).
Only panels advertising `art_rgb565` receive image frames. Chunks are paced at
250 ms with voice text, states, action results and heartbeats ahead of them;
level frames can run between image chunks. Incomplete transfers restart after
10 seconds, before the receiver's 15-second assembly expiry. Reconnect starts a
fresh transfer. The panel runtime and LVGL image ownership are **not yet wired**;
this checkpoint is host-side implementation, not artwork hardware acceptance.

### Panel artwork receiver (alpha.10 development)

The panel now advertises `art_rgb565` only when both fixed 115,200-byte buffers
can be allocated in PSRAM. One buffer assembles the image; the other backs the
LVGL image descriptor for the display component's lifetime. No incomplete image
is shown. Exact dimensions, RGB565LE format, current expected ID, ordered offsets,
chunk sizes, expiry and full-raster SHA256 are checked before the display copy.
Changing `music.art_id`, stopping playback or disconnecting clears the visible
cover. Missing artwork uses a placeholder. Receiving artwork never changes the
view priority: voice remains above music.

The LVGL 9 image widget is enabled explicitly through ESPHome code generation.
Its RGB565 descriptor has a fixed stride, and the image cache is dropped before
the owned display buffer is replaced on the main thread. The 240px square image
is shown above bounded title/artist labels on the 480px square panel. Host tests
use native platform SHA256 to exercise the real dispatcher; firmware uses IDF's
mbedTLS. Hardware memory measurements and visual acceptance are still pending.

### Selected-player controls (alpha.11 development)

The reserved positional target `music` resolves only to the plugin's explicitly
selected `media_player` entity. It conveys no entity ID or service name. The host
obtains a fresh, targeted state snapshot for each tap, checks current feature bits
and availability, then submits at most one allowed service call. Reconfiguration,
disconnect, expiry and missing selection cancel authority. Volume is an absolute
0–1 value, not a relative increment that could be repeated accidentally.

Music state includes `active` (playing or paused), `playing`, availability,
`can_play`, `can_pause`, `can_previous`, `can_next`, `can_volume`, and `volume`.
Paused playback retains its title, artwork and resume button. Older hosts that
omit these fields remain display-only. The panel advertises `music_controls` and
shows previous/play-pause/next plus a volume slider. It sends the slider value only
on release, allows one pending action, and shows accepted/failed/unavailable
feedback. Acceptance means HA accepted the service, not that playback has been
physically verified. Unsupported controls are disabled, and the host checks again
regardless of what the panel displayed.

### Brightness detail (alpha.12 development)

A normal room-tile tap remains explicit on/off. Long-press opens a brightness
slider only for an available light with a supported dimming color mode. Closing
the detail view does not send a command. The release sends one absolute 0–100
brightness intent through the existing pending-action/result path. The host checks
the light's current supported color modes from a fresh snapshot; an on/off-only
light cannot gain dimming authority from the panel's cached state.

State snapshots add `can_brightness` and `brightness` (percent). Missing fields
from an older host disable the detail view. The firmware validates the complete
snapshot before applying it, disables dimming while offline or pending, and keeps
the requested slider value visible while awaiting feedback. A long press does not
also toggle the light when the finger is released. Hardware touch acceptance is
still required; the Game Room's current light entity is a switch-only control.

### Applied configuration acknowledgement (alpha.13 development)

New hosts request `config_ack` in their hello capabilities; panels advertise it
when supported. If both sides support it, the panel sends a sequenced
`config_ack` with the applied revision only after validating and installing the
layout. The host withholds room state and rejects room intents until this matches
its pending revision. An absent acknowledgement times out after five seconds and
reconnects; it does not repeatedly submit configuration within the same session.
Duplicate, unsolicited or wrong-revision acknowledgements invalidate the session.

A host that did not request acknowledgement receives none, preserving the older
reply contract. A new host talking to a panel without the advertised capability
uses the previous configuration-send behavior. This is compatibility behavior,
not evidence that an older panel confirmed application.

### Brightness interaction correction (alpha.14 development)

The agreed v1 plan calls for a **tap** on a dimmable light to open its detail view.
The alpha.12 long-press-only interaction is superseded: tapping a dimmable light
now opens the brightness slider and an explicit Turn on / Turn off button. A long
press also opens that view. Switch-only and non-dimmable light tiles retain direct
on/off taps. This preserves the tested Game Room switch behavior while matching
the planned dimmer interaction. Physical touch acceptance remains outstanding.

### Clock and display policy (alpha.15, not yet hardware accepted)

A panel advertising `clock` accepts a sequenced `clock` message with Unix
`epoch` seconds (2020–2100), signed `utc_offset` seconds (±14 hours), boolean
`format_24h` and `night_enabled`, integer `brightness` and `night_brightness`
(1–100), and `night_start`/`night_end` minutes since midnight (0–1439).
The host sends the current time after connection and every 30 seconds, below
voice, state, artwork and level traffic. Unsupported panels receive no clock
messages. The setting defaults are host time zone, 12-hour display, 100%
brightness, and disabled night scheduling; the optional schedule defaults to
22:00–06:00 at 10%. Equal start/end disables the night interval.

The panel keeps a monotonic clock through host disconnects. Only changed
validated display settings are persisted, not each time packet. After reboot,
NTP supplies UTC and saved settings supply the display offset and brightness.
Until a valid time is available the display reads `--:--` and uses daytime
brightness. An offline panel retains its last UTC offset: a daylight-saving
transition requires the host to reconnect for the corrected offset.

Native tests cover overnight and daytime intervals, midnight/noon formatting,
invalid settings, disconnect continuation and preference reuse. Java tests
cover IANA validation, daylight-saving offsets and voice-before-clock traffic.
This is source/build validation; no physical clock/night acceptance is claimed.

### Cached layout across reboot (development)

The panel saves a validated layout as a versioned, fixed-size record under 3 KiB.
Only page titles, tile labels and allowed tile kinds are saved. Positional IDs are
reconstructed; device values, availability, entity IDs, pending commands and
conversation text are not persisted. An unchanged layout does not trigger another
flash write on reconnect. A configuration acknowledgement follows successful
persistence and display application.

Boot restores the cached pages with unavailable states and disabled actions.
A fresh host configuration and state snapshot are required for control. Unknown
record versions, malformed counts, labels or kinds are ignored. The local Forget
host action clears the cached layout before removing pairing. This is covered by
native reboot/persistence tests; physical reboot acceptance is still outstanding.

### Development: opt-in heartbeat diagnostics

A host may include `diagnostics` in its hello capabilities. Only that connection
then receives a `diagnostics` object on heartbeat replies. Existing hosts receive
the original heartbeat envelope with no added fields. No anonymous diagnostics
endpoint is introduced. Plugin alpha.16 requests diagnostics and shows internal
free/minimum/largest memory, PSRAM free, connection count and maximum loop gap
in its existing status view. It labels samples stale on disconnect or after 15
seconds without a new sample, and clears prior samples on a new handshake.
Only the latest sample is retained; time-series collection and soak reporting are
not implemented. The diagnostic firmware/plugin pair is installed on the tester
and the first live samples have been received; sustained stability is unverified.

The object contains boot-local integer counters: `uptime_ms`, `internal_free`,
`internal_min`, `internal_largest`, `psram_free`, `psram_largest`,
`max_loop_gap_ms`, `connections`, and `rejected_frames`. Memory values are bytes;
internal values use INTERNAL|8BIT capabilities and external values SPIRAM|8BIT.
The minimum internal heap is the allocator's boot-lifetime low-water mark.
Connections count active transport generations, not successful complete setups.
Rejected frames count dispatcher failures; network-layer rejections are not
included. Loop gap is time between runtime loop entries, not network latency or
CPU execution time. Counters reset on reboot and are not persisted to flash.

A fresh sample is taken on each requested heartbeat. Samples contain no entity
names, credentials, conversation text, or artwork. They support measurements;
they do not prove memory stability, responsiveness, or successful soak testing.

### Development: authenticated application upload

Only a firmware built with the native signed-update component advertises
`signed_ota` in hello. Normal/tester firmware has no sink and rejects update frames.
All frames use the existing pinned, authenticated connection, session, increasing
sequence and JSON bounds. A valid room configuration must precede update begin.

- `update_begin`: `board` exactly `guition-esp32-s3-4848s040`, `protocol:1`,
  `size` (signed image bytes, 4096-aligned, 100000..0x6f0000), `sha256` (64 lowercase
  hex characters). One transfer; a concurrent begin is refused.
- `update_chunk`: `offset` matching bytes already accepted and `data` containing
  one 4096-byte chunk as 8192 lowercase hex characters. Host must wait for each
  acknowledgement before sending another chunk. No resume/replay across sessions.
- `update_finish`: requires every byte received. Native digest and signature checks
  precede boot selection. A failed verification is not a successful update.
- `update_cancel`: aborts incomplete work; cannot undo a committed boot selection.
- `update_reboot`: only after verified commit, schedules one delayed safe reboot
  after the reply is queued. If the acknowledgement is lost, reconnect and inspect
  the device; never blindly retry the entire image.

Replies use `type:update_status`, the session and reply sequence, plus
`request_sequence`, `status` (`accepted`, `failed`, `verified`, `rebooting`) and
`received` bytes. During active/committed transfers, normal voice, music, layout
and state frames must stop; only update traffic and heartbeats are allowed.
Control tiles are disabled and any pending touch is cleared. Cancellation needs a
fresh state snapshot to repopulate tiles. After verification the controls stay
disabled until reboot. The clock/status screen reports the transfer state.

Invalid envelope/data, disconnect or expired transfer closes/aborts the unfinished
transfer. Already committed boot selection remains committed. Reconnecting never
replays bytes. The backend only targets application slots; this channel does not
write Wi-Fi, pairing, bootloader or partition-table storage.

Real-dispatcher tests use a fake flash sink to verify routing, full chunk sequence,
commit/reboot requests, cancellation, malformed hex and disconnect cleanup. Native
adapter tests separately cover hash/signature ordering. Both firmware profiles
compile. The host upload worker/UI and signed bootstrap are not installed or
complete, and no real OTA operation has been performed.

## Local discovery advertisement

Development firmware advertises `_ks-sidecar._tcp.local` on port8443 through
ESPHome's mDNS component. TXT fields are `product=ks-sidecar`,
`board=guition-esp32-s3-4848s040`, `protocol=1`, `width=480`, and `height=480`.
The normal ESPHome MAC-suffixed hostname distinguishes panels. Advertisements
contain no pairing secret, certificate private key, household entity identifiers
or conversation data.

Discovery is an address hint only. The plugin must still inspect the certificate,
ask for fingerprint comparison, and require physical pairing approval. A discovered
record must never replace the pin of an already paired panel. Manual private IPv4
entry remains required when multicast discovery is unavailable. Host discovery
UI and actual Dot discovery acceptance are not implemented at this checkpoint.

### Host discovery implementation checkpoint

Plugin alpha.18 adds a user-triggered Find panels action and a discovered-panel
selector. A nonempty manual IPv4 address takes precedence. A scan inspects at
most two local IPv4 multicast interfaces, requests four-second JmDNS listings,
and publishes at most sixteen compatible private IPv4 addresses. It never saves
a selected address, certificate pin or credential automatically. Cancellation
and expired setup runs suppress results; library cleanup runs on the worker.
The settings UI stops waiting after twenty seconds; native/library cleanup is
not claimed to have a hard deadline. No new scan starts while cleanup is pending.

The firmware advertisement and Android discovery found the tester panel on the
actual Echo Dot; see SIDECAR_BETA.md. Multicast can be filtered; manual entry remains required
as a fallback. The pinned JmDNS dependency uses only class files in the DEX
package; its missing version.properties resource has an explicit upstream
VERSION MISSING fallback and is not used for protocol negotiation.


### Discovery lifecycle revision (alpha.20)

The current implementation uses dnsjava3.6.3 only to encode/decode DNS messages.
Sidecar owns one UDP socket on each of at most two private IPv4 multicast-capable
interfaces, sequentially. It sends RFC6762 legacy queries from an ephemeral port
and listens for unicast responses from port5353; it does not join multicast groups,
start resolver services, or use a private Android Context. The supported panel's
response includes PTR, SRV, TXT and A records. Split responses can be assembled
within the scan, with bounded per-kind caches and sixteen result addresses.

Each interface has a four-second window, a200ms receive timeout, at most64 packets
and a9000-byte packet limit. Close directly closes the owned socket to wake receive;
the setup owner interrupts and joins its single worker before returning from stop.
Discovery still supplies address hints only; physical certificate pairing remains
mandatory. The previous JmDNS implementation remains historical acceptance evidence,
not the current shutdown implementation. Actual Dot discovery and three stop-during-scan checks passed; see
SIDECAR_BETA.md for the measured scope.

Sources: https://www.rfc-editor.org/rfc/rfc6762#section-6.7 and
https://github.com/dnsjava/dnsjava/tree/v3.6.3 (BSD-3-Clause; packaged license).
