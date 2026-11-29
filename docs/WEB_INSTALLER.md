# Companion screen web installer

`site/` is a static, responsive setup guide using ESP Web Tools 10.1.1. It explains
both halves: ESPControl-derived firmware on a Guition ESP32-S3-4848S040, and the
Android plugin on Kiosk Satellite. It does not install Android on an ESP32.

The page links to the upstream-recommended MakerWorld case/stand without copying
model files. It includes a local-only action-name helper; no HA token, Wi-Fi
password or local device access is requested by the website. ESP Web Tools loads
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
  --firmware-build panel/.esphome/build/espcontrol-4848s040/build \
  --esphome-license /path/to/esphome-source/LICENSE \
  --plugin-zip /path/to/esp32-companion-0.1.0-alpha.1.zip
```

The optional plugin ZIP must have a matching `.zip.sha256` sidecar. The builder
checks its checksum and plugin ID before making the direct download available.
Without it, the guide explains how to obtain the CI artifact.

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
- Use a spare supported panel for an actual fresh USB installation, Wi-Fi hotspot
  provisioning, HA discovery/encryption and plugin pairing. An OTA test on an
  already-provisioned panel does not verify first-time onboarding.
- Publish a downloadable plugin build alongside the guide so installation does
  not depend on access to GitHub Actions artifacts.
- Keep the firmware explicitly experimental until these tests pass. Do not
  silently publish a stable Community Plugins release.

Sources: https://esphome.github.io/esp-web-tools/ and
https://jtenniswood.github.io/espcontrol/getting-started/install.

## Physical test — 2026-11-29

Companion4 factory image was flashed after a full USB erase; the setup hotspot
and user Wi-Fi provisioning worked. This exposed a blank configuration page:
the upstream web loader rejects unrecognized custom firmware version suffixes.
Companion5 pins the loader query to the upstream base version; its OTA update
and normal browser UI were verified. Native JSON backup restore matched all
settings, and the existing HA encryption key was reprovisioned through the API.
Do not use a raw flash-partition restore as the documented setup/recovery flow.
Browser serial flashing and completely new HA enrollment remain unverified.
