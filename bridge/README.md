# Legacy bridge (optional reference)

The original Python implementation uses Kiosk's internal paired companion protocol. The new plugin replaces it. The bridge is retained for development comparison and rollback; do not run both against one panel.

Configure `COMPANION_BIND` (LAN address of the bridge), `COMPANION_DOT` (kiosk IP), `COMPANION_PORT`, `COMPANION_ID` (unique identity), `COMPANION_NAME`, `HA_URL`, `PANEL_SERVICE`, `HA_TOKEN_FILE`, and optionally `COMPANION_STATE`. The server accepts invitations only from the configured kiosk and verifies its identity. It currently supports HTTP on kiosk port 2324 only. Do not expose it to the internet.

Keep pairing state and HA tokens outside the repository, readable only by the service account. Defaults are loopback/example values, not a working deployment. Install requirements and run `python3 bridge.py` in your environment. Unlike the plugin, this bridge requires a separately supplied HA token.
