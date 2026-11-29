# Contributing

Use the published Kiosk Satellite SDK. Do not copy application implementation into this independent plugin. Keep SDK provenance and Apache-2.0 notices with vendored interfaces/tooling.

Never commit HA tokens, device exports, Wi-Fi credentials, pairing nonces, captured transcripts, personal screenshots, or firmware containing credentials. Use synthetic text in tests. Restrict action names to the documented ESPHome companion actions; don't broaden permissions without explaining why.

Build and run tests as described in README.md. Describe which kiosk and panel hardware you tested. A passing build is not proof of voice/audio behavior. Keep changes to the panel's music and Wi-Fi behavior explicit and independently tested.
