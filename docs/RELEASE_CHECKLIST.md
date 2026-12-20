# Release checklist: internal → closed → production on Google Play

This is the part of shipping that code cannot do: Play Console declarations, tester management, and
the on-device checks CI is unable to run. The build side is automated by
[`.github/workflows/release.yml`](../.github/workflows/release.yml); this file is everything around it.

Items marked **⚠ blocks production** will stop a production release if skipped. Check them in order.

---

## 1. One-time GitHub setup

| Where | What | Why |
|---|---|---|
| Settings → Environments → **`release`** | Create it; add yourself as **required reviewer** | CI has no instrumented tests. The approval click is the last human gate before anything is signed. |
| `release` environment → Secrets | `FASTBEAT_KEYSTORE_BASE64`, `FASTBEAT_KEYSTORE_PASSWORD`, `FASTBEAT_KEY_ALIAS`, `FASTBEAT_KEY_PASSWORD` | The **upload** key. The publish job fails loudly if any is missing — it never ships unsigned. |
| `release` environment → Secrets | `PLAY_SERVICE_ACCOUNT_JSON` | A Google Cloud service account with *Release to testing tracks* permission in Play Console → Users and permissions. |
| `release` environment → Variables | `PLAY_TRACK = internal` | Turns the Play upload on. Every release then lands on the internal track; you promote it by hand. |
| Settings → Branches → `master` | Require the **Build / Assemble, lint, unit test** check | A workflow can report failure; only branch protection can block the merge. |

Base64 of the keystore, in PowerShell:

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("fastbeat-release.jks")) | Set-Clipboard
```

**Keep an offline copy of the upload keystore and its passwords.** With Play App Signing, a lost
upload key can be reset through Play support, but it takes days and blocks every release meanwhile.

## 2. How a release flows

1. Merge a PR whose commits include `feat:` (minor), `fix:`/`perf:` (patch) or `feat!:` (major).
   `docs:`, `chore:`, `test:`, `ci:` merges build and verify but release nothing.
2. **Release** workflow: `verify` (the full CI gate) → `tag` (pushes `vX.Y.Z`) → `publish` waits for
   your approval in the `release` environment.
3. Approve. It builds the signed AAB and APK, checks the signatures and that the APK's versionName is
   the tag, publishes a GitHub Release (AAB, APK, `mapping.txt`, SHA256SUMS), and uploads the AAB and
   mapping to the **internal** track with "What's new" text taken from the `feat`/`fix` commit subjects.
4. In Play Console, **promote** the internal release to closed testing (Testing → Closed testing →
   Create release → *Add from library*). Promotion re-uses the same AAB; nothing is rebuilt.

If `publish` fails after the tag exists, use **Re-run failed jobs** on that run, not a new run.

## 3. Play Console declarations (App content) — ⚠ blocks production

| Declaration | FastBeat's answer | Notes |
|---|---|---|
| Privacy policy | `https://github.com/ajay99511/FastBeat/blob/master/PRIVACY.md` | Must be a public URL. Re-read it after any data-handling change. |
| Data safety | **No data collected, no data shared** | True as of this release. Backup files and crash notes are written only to places the *user* picks and are never transmitted by the app, so they are not "collection" in Play's sense. If network access is ever added, this form changes first. |
| Ads | No ads | |
| App access | All functionality available without special access | No login. |
| Content rating | Complete the questionnaire (a media player with no user-generated content) | Required before any production release. |
| Target audience | 13+ or 18+; do **not** select under-13 age groups | Selecting children brings in the Families policy and its extra requirements. |
| **Foreground service permissions** | `FOREGROUND_SERVICE_MEDIA_PLAYBACK` → *Media playback* | Play asks for a short description and a **video** showing playback continuing in the background with the notification visible. |
| **Photo and video permissions** | `READ_MEDIA_IMAGES`, `READ_MEDIA_VIDEO` are core functionality (gallery and video player) | Play's policy requires broad photo/video access to be the app's core purpose. Describe the Images and Video tabs. |
| Health, financial, news, government | Not applicable | |

`WRITE_SETTINGS` (Shrink-it ringtones) is a special permission, not a Play-restricted one; it needs no declaration, but the listing should mention setting ringtones.

## 4. Store listing

- App icon 512×512, feature graphic 1024×500, at least 2 phone screenshots (the generator in
  [`snapshots/`](../snapshots/README.md) produces them).
- Short description (≤80 chars) and full description — [`release_notes.md`](../release_notes.md) has drafts.
- Category: Music & Audio. Contact email. No ads, no in-app purchases.

## 5. Testers and production access — ⚠ blocks production

- **Personal developer accounts created after 13 Nov 2023** must run a **closed test with at least 12
  testers who stay opted in for 14 consecutive days** before Play lets you apply for production. The
  clock counts *opted-in testers*, not invites; a tester who opts out resets nothing but no longer
  counts. Organization accounts are exempt. Check Dashboard → *Apply for production access*.
- Internal testing: up to 100 testers by email list, available within minutes, no review. Use it for
  your own device checks of every build.
- Closed testing: add testers with an **email list or a Google Group** (a group is easier to grow).
  Share the opt-in link from Closed testing → Testers. Ask testers to install **from Play**, not a
  sideloaded APK: only Play installs report crashes to Android vitals.
- Tell testers where diagnostics live: **Me → Backup & restore → Export diagnostics** produces a text
  file they can send you after a crash.

## 6. Before promoting a build out of internal — on a device

CI proves the code compiles, unit tests pass, R8 succeeds and style is clean. It does **not** run the
app. These are the checks that do:

| Check | How | Pass when |
|---|---|---|
| Upgrade keeps data | Install the previous Play version from the internal track, use the app, then update **from Play** to the new one | Playlists, stats and resume positions are unchanged |
| Upgrade keeps data (debug, scripted) | `python tools/device_data_check.py upgrade --apk app/build/outputs/apk/debug/FastBeat-debug.apk` | Script prints PASS |
| Uninstall → reinstall → restore | `python tools/device_data_check.py reinstall --apk …` then restore from Me → Backup & restore | Script prints PASS; the in-app summary shows a high match count |
| Automatic backup | Choose a folder (e.g. Documents/FastBeat), leave the app, check a `fastbeat-auto-*.json` appears; reinstall, choose the same folder | The app offers to restore the found backup |
| Crash capture | On a debug build, trigger a crash, reopen, Export diagnostics | The report lists the crash and (Android 11+) the exit reason |
| Edge-to-edge (targetSdk 36) | Android 15/16 device: every tab, the video player, the Backup screen | Nothing is drawn under the status or navigation bar |
| Oldest supported | API 26 emulator | Launches, plays audio and video |
| Accessibility | TalkBack through Me → Backup & restore | Every control is announced; results are read out |

**Signing note:** an APK you build locally (upload key) cannot be installed over a Play-installed
build (Play app-signing key) — Android rejects the signature mismatch, and the only way across is an
uninstall, which deletes the data. Test upgrades through the internal track, or with debug builds on
both sides.

## 7. Production rollout

- Start a **staged rollout** (10–20 %), watch Android vitals for 2–3 days, then widen. Play's
  bad-behaviour thresholds are a user-perceived crash rate of 1.09 % and ANR rate of 0.47 %.
- Vitals de-obfuscates stack traces with the `mapping.txt` the workflow uploaded; the same file is
  attached to the GitHub Release for manual use.
- Halting a staged rollout stops new installs; it does not roll anyone back. A fix is a new release
  with a higher versionCode.

## 8. Versioning rules that cause rejections

- Every upload needs a **higher versionCode** than anything Play has seen, on any track. FastBeat's
  versionCode is the commit count (`git rev-list --count HEAD`), so it only goes up; never upload a
  build from an older commit.
- Target API: Play requires apps and updates to target a recent API level (API 35 since Aug 2025).
  FastBeat targets 36.
- 16 KB memory pages: required for updates targeting Android 15+. The only native libraries are
  AndroidX's (`graphics-path`, `datastore`), and the release APK passes
  `zipalign -c -P 16 -v 4` (checked 2026-12-19). Re-check whenever a dependency with native code is added.
