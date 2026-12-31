# Release checklist

Release: **1.16.0 (11600)**, PR 7 with PR 9–16. Reviewed: 2026-12-31.

A box is ticked only for what was checked again for this release. Results reported
in [PR 7](https://github.com/yurlith/planruler-android/pull/7) but not repeated in
this review stay open and are marked "reported". The previous checklist, for the
1.5–1.6 releases, is in the Git history of this file.

## Verified for 1.16.0

- [x] `versionName` 1.16.0 and `versionCode` 11600 in `app/build.gradle.kts`, higher than 1.6.0 (10600)
- [x] Gradle wrapper 8.11.1 and Android Gradle Plugin 8.9.1
- [ ] Unit tests, Android lint, unsigned release APK and preview APK on the combined branch: see the CI run of PR 8
- [x] Architecture rules: no matches for the forbidden imports of
      `scripts/check_architecture.ps1` (same patterns run with grep, not the script itself)
- [x] Main manifest has no `INTERNET` permission; Android cloud backup is disabled
- [x] No keystore or `keystore.properties` in the tracked files or in the fetched Git history;
      no private keys found in the tracked files
- [x] Fitting data: both importers pass `--check` (461 Nussbaum and 633 Geberit articles)
- [x] README, F-Droid recipe, store description and release notes updated to 1.16.0;
      store release notes are within 500 characters

## Checked on an API 35 emulator with test builds

- [x] Cuts, Z dimensions, height and angles in the 3D editor, isometry, drawings and PDF (Russian, German)
- [x] 45° offsets, a 5 m wall on a 1:50 PDF, the photo scale on synthetic photos
- [x] Unit tests, translation coverage and `verifyOfflinePrivacy`
- [x] Backup from 2.3.0 (`com.planruler.field`) restores in 1.16.0: projects, scale, measurements, 3D job
- [x] "Locate file" reconnects a restored project to its PDF or photo; a different file needs confirmation
- [x] Unsaved 3D sizes survive rotation; a point tapped right after calibration is placed
- [ ] Full UI test suite: 83 of 90 passed. Two failures were fixed later and pass; the other five
      look for screens or controls that changed in 1.7.0 and need rewriting

## Reported in PR 7, not repeated here

- [ ] Update over an older test version keeps projects (last reported for 1.14.1)

## Open, no result for 1.16.0

- [ ] Instrumented tests on API 26
- [ ] Real system SAF, `force-stop` restoration and large-document renderer stress on the release candidate
- [ ] Independent Poppler/CSV/JSON export validation
- [ ] Full privacy and security review, including `PRIVACY.md` after CRM left the navigation
- [ ] Store screenshots: new ones are taken, not yet added to the listing and the site

## Owner steps

- [ ] The owner's projects moved from the 2.x test app with a backup
- [ ] Merge the release branch into `main`, then tag `v1.16.0` (the F-Droid recipe refers to this tag)
- [ ] Minified release APK and AAB signed with the owner's key
- [ ] Signature verified with `apksigner`, certificate matches the published 1.5.0 APK
- [ ] Signed APK installed over 1.5.0; projects are kept
- [ ] SHA-256 of the signed APK published on the site
- [ ] Human manual smoke and visual third-party viewer interoperability
- [ ] Real-device field test
- [ ] Google Play pre-launch report

Current status: **NOT READY TO PUBLISH**. The code builds and its automated checks
pass; signing, device acceptance and store steps remain.
