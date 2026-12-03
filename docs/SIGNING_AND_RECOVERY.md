# Firmware signing and recovery

Status: release procedure defined; release identity provisioning and recovery
exercise are still open gates. The Game Room tester uses a development identity.
This document does not authorize replacing that identity or erasing a panel.

## Separate identities

The panel's TLS certificate identifies a paired device. The firmware publisher's
RSA-3072 key authorizes application updates. Neither is a Home Assistant token.
Exporting an editor layout does not back up pairing credentials or signing keys.

Development/test keys must not become the public release identity. Before the
first distributable firmware, the maintainer must provision a dedicated publisher
key outside source control and record its public SPKI SHA-256 fingerprint. Keep
the private key out of release assets, logs, configuration exports and CI artifacts.
The existing release workflow builds the Android plugin only; it does not establish
firmware signing or firmware release provenance.

## Key custody gate

Before signing a public candidate:

1. Record the responsible maintainer, public fingerprint and creation date in the
   release evidence. Do not put private storage locations in public documentation.
2. Keep the signing copy owner-readable only. Keep a separately protected backup
   outside the signing machine; access to the repository alone must not grant it.
3. Restore the backup into an isolated private temporary location and verify that
   its derived public fingerprint matches. Sign a disposable application and
   verify the result using only the public key. Remove the restored working copy.
4. Record that restoration test and retain the public verification key with every
   signed release. A backup file's existence is not a successful restoration test.

No release-key backup or restoration has yet been verified for this project.
Do not check off this gate from the development-key tests.

## Artifact gate

For each release, record the exact source commit, board, tool versions, unsigned
application hash, signed application hash, publisher fingerprint and dependency
notices. Run `tools/sign_firmware.py` and `tools/build_signed_factory.py` using the
pinned build environment; use their argument help rather than guessed offsets.
The installer packager verifies the signed application against its source build.

The supported board is Guition ESP32-S3-4848S040. Factory images are for first
installation and require erasing device state. Routine updates send the signed
application through the paired host to the inactive slot. A matching SHA-256
checksum is necessary but does not replace signature verification.

## Recovery boundaries

- Interrupted download or transfer: let the paired host reconnect and inspect
  status. Do not erase Wi-Fi, pairing or the running application as a first step.
- Failed pending boot: the rollback-capable build can return to a previously
  valid slot if one exists. Verify the actual slot state; do not assume that any
  inactive slot is a usable backup.
- Lost Wi-Fi: use the documented USB provisioning path for this build. Restoring
  an editor JSON export cannot restore network credentials.
- USB recovery: identify the exact board and current partition/slot state, back
  up settings privately, and use a known-compatible signed application and
  bootloader. Historical unsigned USB instructions are not a migration recipe.
- Full erase: treat it as a new installation requiring Wi-Fi provisioning and
  physical pairing approval. Never describe this as a settings-preserving update.

A real power interruption during update and a fresh browser installation remain
unverified. Software disconnect tests do not cover those events.

## Lost or compromised publisher key

Stop distributing affected updates and document the affected fingerprint and
release hashes. The current project has no validated remote signing-key rotation
procedure. Do not advertise a new-key image as a routine OTA upgrade. Retain the
last trusted compatible artifacts; plan and test a USB migration with a spare
panel before publishing recovery instructions. Do not burn eFuses as a workaround.

Implementation references: [signing tool](../tools/sign_firmware.py),
[factory packager](../tools/build_signed_factory.py),
[update design and IDF sources](FIRMWARE_UPDATE_DESIGN.md),
[release gates](RELEASE_CHECKLIST.md).
