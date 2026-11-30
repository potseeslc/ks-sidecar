# Development USB updates (Guition ESP32-S3-4848S040 only)

The current standalone firmware has no OTA updater. Do not use this procedure on
another board or treat it as the finished public installation flow.

## Preserve existing settings

- Confirm the serial device's MAC matches the intended test panel.
- Back up the host plugin configuration privately. It contains pairing credentials.
- Preserve the existing partition table, bootloader, OTA selection and NVS.
- Use the application image (`firmware.ota.bin`), **not** the factory image.
- Determine the active app partition from this device's boot information. Do not
  assume an address from another board or installation.
- Keep a verified previous application image for recovery. A truncated read is
  not a backup. Store flash reads outside the repository with private permissions.

For the development partition table in this repository, NVS starts at `0x9000`
with length `0xd000`; app0 starts at `0x20000`. These facts do not prove app0 is
active on an arbitrary device. Never erase NVS as an update troubleshooting step.

## Serial read failures

A known-good Apple data cable directly connected to the Mac still produced
corrupted reads through the temporary esptool stub, including at 115200 baud and
with a single outstanding read frame. That evidence does not establish a bad
cable. Check for competing processes using the serial port first.

The ESP32 ROM reader can be selected with `--no-stub`. It reads small blocks and
is substantially slower. Our ROM-reader backup is still under validation; do not
claim it is a verified recovery path until the complete image and device digest
have been checked. A successful small NVS read does not prove a full image read
will succeed.

Keep the device powered while a read is in progress. Do not run simultaneous
serial commands or restart a read merely because progress is slow. After it
finishes, check its exit status, complete byte count, image validity and checksum.
Only then proceed with an application-only write and verify the written image.

## After an update

Verify automatic Wi-Fi reconnect, unchanged certificate fingerprint, retained
pairing, and authenticated host connection. Then check room states, one explicit
control action, voice overlay and disconnect behavior. Keep unrelated panels on
their existing firmware. USB flashing alone is not beta acceptance.
