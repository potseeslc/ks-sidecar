# KS Sidecar beta development

The `feature/ks-sidecar` branch develops a plugin-managed companion for the
Guition ESP32-S3-4848S040 (480×480). It is not a completed beta release.
The existing ESPControl conversation transport remains functional as a fallback.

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
