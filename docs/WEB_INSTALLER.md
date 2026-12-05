# KS Sidecar web installer

`site/` is a static, responsive setup guide using ESP Web Tools 10.1.1. It explains
both halves: standalone Sidecar firmware on a Guition ESP32-S3-4848S040, and the
Android plugin on Kiosk Satellite. It does not install Android on an ESP32.

The page links to the upstream-recommended MakerWorld case/stand without copying
model files. Pairing and page configuration happen in the Android plugin; the guide does not
request a Home Assistant token or pairing credential. Wi-Fi provisioning uses
Improv Serial through the installer’s USB connection. ESP Web Tools loads
from unpkg only once the firmware is available and Web Serial is supported.

## Build a preview

For the guide alone:

```sh
python3 tools/build_site.py --output /tmp/companion-guide
python3 -m http.server 8080 --directory /tmp/companion-guide
```

Open localhost:8080. Firmware is deliberately unavailable in a guide-only build.
To stage the real installer, first compile the panel with ESPHome 2026.11.1, then:

```sh
python3 tools/build_site.py --output /tmp/companion-installer \
  --firmware-build firmware/.esphome/build/espcontrol-4848s040/build \
  --esphome-license /path/to/esphome-source/LICENSE \
  --plugin-zip /path/to/esp32-companion-0.2.0-alpha.15.zip
```

The optional plugin ZIP must have a matching `.zip.sha256` sidecar. The builder
checks its checksum and plugin ID before making the direct download available.
Without it, the guide explains how to obtain the CI artifact.

The builder rejects generated source without the standalone runtime/server and
marks its manifest as first-install-only for the exact board. The page rejects
legacy, wrong-board or multi-part manifests before loading the installer. These
checks prevent accidental mixing; they are not firmware signing or provenance
verification. Signed distribution remains a separate release gate.

The builder copies the merged factory image at offset zero, separate OTA image,
manifest, checksums, upstream license/required notice and dependency notices from
the build tree. Review that notice bundle before public distribution; collecting
license files is not a substitute for checking the final dependency composition.
Never include secrets.yaml, configuration exports or household-specific binaries.

Serve the staged directory over HTTPS for public Web Serial access. Keep firmware
and its manifest on the same origin. No service worker caches old firmware.

## Acceptance before public launch

- Check desktop and narrow layouts, keyboard navigation and unsupported browsers.
- Confirm missing manifests fail closed; matching board checkbox gates the button.
- Confirm manifest references the merged factory binary, not the OTA binary.
- Use a spare supported panel for an actual fresh USB installation, Improv Serial
  Wi-Fi provisioning and direct plugin pairing. An application-only update on an
  already-provisioned panel does not verify first-time onboarding.
- Publish a downloadable plugin build alongside the guide so installation does
  not depend on access to GitHub Actions artifacts.
- Keep the firmware explicitly experimental until these tests pass. Do not
  silently publish a stable Community Plugins release.

Sources: https://esphome.github.io/esp-web-tools/ and
https://jtenniswood.github.io/espcontrol/getting-started/install.

## Historical ESPControl prototype test — 2026-11-29

This history does not validate the standalone installer described above.

Companion4 factory image was flashed after a full USB erase; the setup hotspot
and user Wi-Fi provisioning worked. This exposed a blank configuration page:
the upstream web loader rejects unrecognized custom firmware version suffixes.
Companion5 pins the loader query to the upstream base version; its OTA update
and normal browser UI were verified. Native JSON backup restore matched all
settings, and the existing HA encryption key was reprovisioned through the API.
Do not use a raw flash-partition restore as the documented setup/recovery flow.
Browser serial flashing and completely new HA enrollment remain unverified.

## Standalone guide verification — 2026-11-29

The current guide was rendered and inspected at desktop and 390-pixel mobile
widths. A headless-browser check found no page errors or horizontal overflow.
Missing firmware, legacy manifests, a wrong board and an OTA-image manifest
kept the installer hidden. A simulated compatible manifest still required the
board/first-install checkbox; clearing it hid the installer again. The simulator
replaced the USB component and did not flash hardware.

A local bundle staged successfully from the standalone build with the plugin
checksum checked and 78 distinct dependency notices collected. It has not been
published. This validates staging and page behavior, not clean onboarding, USB
flashing, dependency-license completeness, signed OTA or interrupted recovery.


## Configure room controls in the plugin

1. Under Connection, find and select the panel, or enter its private IPv4 address.
   A manual address overrides discovery. Verify the fingerprint and approve pairing
   on the panel, then turn off Preview only to connect.
2. Enable **Visual editor** in the plugin settings. Copy the editor address into a
   browser on the same LAN and sign in with the Dot's Kiosk Remote Admin password.
   The editor runs on the Dot, not the ESP32. See [Visual editor](visual-editor-v2.md).
3. Choose six or nine positions per page. Select a tile, choose a supported type,
   entity and friendly label, then save the tile. Add Subpage tiles to navigate
   between pages, including a return tile in each submenu.
4. Choose an optional screensaver: None, Clock, Music artwork, or Clock / music
   artwork. Set its idle timeout. Select the music player in the plugin settings.
5. Apply the layout and check the panel acknowledges it. Test one light or switch
   and restore its original state. Export a layout backup from the editor.

Only advertised tile types/options are usable; the full ESPControl catalog is not
implemented. All device controls continue through the Dot. The screen requires no
Home Assistant token. This workflow does not prove clean first-time USB onboarding;
that remains a separate acceptance check.

Legacy ESPHome action fields appear only when standalone mode is disabled.

### Optional page presets (alpha.21)

Under Room controls, enable **Add a page from a preset**. Choose **Room overview**
(lights, temperature, humidity, presence and media status) or **Lights and scenes**
(lights plus two scene/script buttons). Select only the devices you want; empty
fields are omitted. Give the new page a name, press **Review and add**, then review
its targets before confirming. Existing pages are preserved and the new page is
appended. The three-page limit still applies. Names and order can be edited under
Room pages afterward. Media status does not change the separate Now playing source.

Preset creation never changes device states. Any settings change, cancellation,
expired confirmation or active firmware update prevents a pending preset from
being applied. The preset builder does not guess a room or choose entities for you.


## Signed first-install bundle preparation (development)

The ordinary `build_site.py` path still refuses signed-development outputs.
`tools/build_signed_factory.py` is a separate offline packager; it does not flash anything:

```sh
python tools/build_signed_factory.py \
  --build /path/to/signed-development/build \
  --signed /path/to/guition-480.signed.bin \
  --public-key /path/to/publisher-public.pem \
  --output /path/to/new-staging-directory
```

Run it in the pinned ESPHome/esptool environment after `sign_firmware.py` has
produced the application and adjacent JSON metadata. It verifies the application
signature against the supplied public key, compares the signed application prefix
to this build's unsigned application, validates the exact partition map and
rollback configuration, and rejects hardware Secure Boot/encryption provisioning.
It accepts only erased initial OTA data, never copied device selection records.
It assembles only bootloader, partition table, erased OTA data and signed app0;
the NVS region must remain erased bytes. Existing output directories are refused.

The output contains a merged first-install image, signed application and metadata,
public verification key, and `BUILD.json` digests. This bundle requires a full
first-install erase; it must never be used as a settings-preserving update. The
public key is supplied by the publisher: passing verification does not establish
who that publisher is, approve a development key for release, or prove the build
contains no compiled-in secrets. Review the source/build provenance separately.
No signing private key, saved Wi-Fi or pairing partition is copied by the packager.

The current tester application was packaged locally and its signature verified;
partition corruption, saved OTA records, missing rollback and hardware-security
configuration rejection tests pass. A fresh browser installation of this bundle,
Wi-Fi onboarding, and first pairing remain untested. The development key and this
local bundle have not been published. Dependency notices and approved publisher
key policy are still required before distribution.


### Stage the signed web installer locally

Supply `--signed-app` and `--verification-key` together with the signed build
folder, ESPHome license and plugin ZIP to `tools/build_site.py`. It invokes the
verified packager directly, collects dependency notices, and generates the
first-install manifest. The manual OTA download contains the signed app, not
the unsigned generated OTA file. The page requires the signed manifest's erase
flags and the existing matching-board confirmation before loading/enabling USB.
These flags express first-install intent; they do not replace the user's erase
selection in ESP Web Tools. A clean install must erase prior device state.

The 2368ec9 development application and alpha.22 plugin were staged together
locally. All output checksums and the signed OTA alias matched. Simulated browser
tests cover missing/wrong manifests, signed erase flags, insecure/unsupported
browsers and checkbox toggling. They replace the USB component and do not claim
real browser flashing. No bundle has been published or flashed by these tests.


### Cryptographic packaging regression checks

`tools/test_signed_factory_integration.py BUILD_DIRECTORY` signs a real compiled
application with a disposable RSA-3072 key, stages it, and checks the embedded
application and blank storage regions. It then rejects six cases: existing output,
wrong verification key, forged key metadata, a different source build, altered
firmware with consistently rewritten source/file hashes, and saved OTA state.
Rejected inputs must not create an output directory. These checks passed locally
against the signed-development build and run after that profile compiles in CI.
They use no household signing key and never contact hardware or publish artifacts.


### Notice traceability

`THIRD_PARTY_NOTICES.zip` includes `NOTICE_INDEX.json`. Each collected candidate
lists its named build component, relative source path, SHA-256 and archive path.
Identical notices may share one archive entry, but every source occurrence remains
in the index. Absolute build-machine paths are not recorded. The index covers
candidate notices from dependency trees, which can include unused subcomponents;
it is not an inventory of linked code or approval of binary distribution.

Local staging verified all 111 indexed source occurrences against their 78 unique
notice files, including Montserrat's OFL and named LVGL, mDNS, cJSON and mbedTLS
components. Explicit ESPControl/ESPHome notices are also retained in the archive.

### Compiler runtime notices

Firmware staging also requires the GCC and newlib notice trees shipped with the
compiler recorded in `project_description.json`. Missing or empty GCC runtime
exception/GPL and newlib/libgloss notice files stop staging. These are indexed as
`toolchain-gcc` and `toolchain-newlib`; they are not taken from the host's default
compiler. The development linker map contains retained sections from libgcc,
libstdc++, libc and libm, which were outside the earlier ESP-IDF notice tree.
The collected trees remain a superset of candidates, not a completed per-object
license review or approval of a release.

### Embedded processor notices

Some ESP32-S3 Xtensa configuration headers contain their copyright and permission
blocks in the source rather than in a file named LICENSE. Staging includes the
headers from this build's `components/xtensa/esp32s3/include/xtensa/config` directory
as notice carriers, retaining their full text and source path/hash in the index.
This does not infer a license for binary HAL objects or replace the linked-input
audit. Other embedded notices still need review against the selected build.
