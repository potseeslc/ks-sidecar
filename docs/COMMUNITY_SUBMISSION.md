# Community Plugins submission

Reviewed 2026-11-29 against the [official submission guide](https://github.com/jxlarrea/kiosk-satellite-plugins#submit-your-plugin),
[issue form](https://github.com/jxlarrea/kiosk-satellite-plugins/blob/main/.github/ISSUE_TEMPLATE/submit-plugin.yml),
and [validator](https://github.com/jxlarrea/kiosk-satellite-plugins/blob/main/tools/community_plugins.py).

## Required before submission

- Public GitHub repository containing one plugin, complete source, recognized license.
- Stable release with manifest, ZIP and SHA-256 checksum built AND uploaded by
  GitHub Actions. The validator checks the asset uploader is github-actions[bot].
- README explaining behavior, settings, data destinations and an Installation
  section with the official install button. Do not claim listing before approval.
- Descriptive name, unique persistent plugin ID and minAppVersion naming an
  actual published Kiosk release.
- Optional icon: 256x256 PNG referenced by manifest, own art or permitted related
  service logo; no Kiosk logo. A generic icon is allowed.
- Submit from the repository owner's GitHub account. Organization repositories
  require public membership.

## Process

1. Complete the hardware checklist and audit any firmware binary's dependencies.
2. Publish a tested stable release through the release workflow.
3. From an upstream SDK checkout, run:
   `python3 tools/community_plugins.py check https://github.com/potseeslc/kiosk-esp32-companion`
   (set GITHUB_TOKEN if rate limited).
4. Owner opens a Submit a plugin issue in jxlarrea/kiosk-satellite-plugins with
   the repository URL and confirms authorship/maintenance, source availability,
   and honest disclosure of data handling.
5. Automated checks respond in about 1–2 minutes. Fix failures, publish a new
   release if needed, then edit the issue to rerun checks.
6. A maintainer reviews the code and approves. Listing follows within 12 hours.
   Latest stable releases are checked twice daily. Private/archived repositories
   and invalid releases can be removed from the listing until fixed.

## Current readiness

Development alpha, not submitted. Hardware acceptance and a stable release remain
pending. The initial manually attached draft assets were replaced by the Actions release
workflow on 2026-11-29; all three uploaders were verified as github-actions[bot].
The workflow can refresh a draft without publishing it. A successful build alone does not establish device compatibility.
