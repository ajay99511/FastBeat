# Privacy Policy

**FastBeat (Offline Media Player)** — application ID `com.local.offlinemediaplayer`

**Effective:** 2026-10-08 · **Last updated:** 2026-12-19
**Contact:** Ajay Elika — ajayelika99511@gmail.com

> **Why this file exists in the repository rather than only on a website.** Google Play requires a
> privacy policy URL for every app, including one that collects nothing. Keeping the policy next to
> the code means it is versioned with the behaviour it describes, and a change to it shows up in a
> diff and needs a review like any other change. Link to its rendered URL from the Play listing.

---

## The short version

**FastBeat collects nothing, sends nothing, and has no way to.** There are no accounts, no analytics,
no crash reporting, no advertising, and no third-party SDK that phones home. Everything the app
knows about you — your library, playlists, play counts, streaks, resume positions, theme — is stored
on your device and goes no further.

This is not a promise resting on good intentions. **The build strips the `INTERNET` permission from
the shipped app**, with `tools:node="remove"` in
[`AndroidManifest.xml`](app/src/main/AndroidManifest.xml), so the manifest merger removes it even if
some future dependency declares it. An Android app without `INTERNET` **cannot open a network
connection at all**. You can verify this yourself for any build:

```bash
aapt dump permissions FastBeat-release.apk | grep INTERNET   # expect: no output
```

That makes the claim checkable from the APK alone, which is the only form of a privacy claim worth
anything.

---

## What the app accesses on your device

The app requests these permissions, and nothing it reads through them leaves the device.

| Permission | Why | What it does **not** do |
|---|---|---|
| `READ_MEDIA_AUDIO`, `READ_MEDIA_VIDEO`, `READ_MEDIA_IMAGES` | Find and play the music, videos and photos already on your device. | Upload, copy off-device, or scan anything other than media. |
| `READ_MEDIA_VISUAL_USER_SELECTED` | Honour Android 14+ "Select photos and videos" so a partial grant survives past one session. | Widen a partial grant. If you select five photos, the app sees five photos. |
| `READ_EXTERNAL_STORAGE` (Android 12L and below only) | The pre-Android-13 equivalent of the above. Capped with `maxSdkVersion="32"`. | Apply on modern Android at all. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_MEDIA_PLAYBACK` | Keep playback running when the app is in the background. | Run when you are not playing anything. |
| `WAKE_LOCK` | Stop the device sleeping mid-playback. | Hold the device awake outside playback. |
| `POST_NOTIFICATIONS` | Show the playback notification and its controls. | Send promotional or any other notification. |
| `WRITE_SETTINGS` | Set a Shrink-it clip as your ringtone, notification or alarm sound. Off until you switch on "Modify system settings" for FastBeat, which the app only asks for when you choose to set a sound. | Change any other system setting. |
| `WRITE_EXTERNAL_STORAGE` (Android 9 and below only) | Save Shrink-it clips into the shared Ringtones folder. Capped with `maxSdkVersion="28"`; newer Android needs no permission for this. | Apply on Android 10 and later, or write anywhere other than `Ringtones/FastBeat/`. |
| `ACCESS_NETWORK_STATE` *(arrives transitively from Coil)* | Nothing, in practice. | Enable network access — without `INTERNET` it can observe connectivity and nothing else. |

You can revoke media access at any time in **Settings → Apps → FastBeat → Permissions**. The app will
show an empty library rather than misbehave.

---

## What the app stores, and where

All of it lives in the app's private storage on your device — a local **Room** database and
**DataStore** preference files, readable by no other app on a non-rooted device:

- Your media library index: titles, artists, albums, durations, file paths, thumbnails.
- Playback history, play counts, listening time, daily streaks and the statistics on the "Me" screen.
- Resume positions ("continue watching") and bookmarks.
- Playlists and queue state.
- Preferences: theme, sort orders, equalizer settings.

**Uninstalling the app deletes all of it.** Your actual media files are untouched by an uninstall —
they are yours and live in your device's own storage, not inside the app.

### Deleting media from inside FastBeat

On Android 11+ a delete from the app **moves the file to the system trash**, where Android keeps it
for about 30 days and you can restore it from your gallery or files app. On older versions the
delete is permanent and immediate. The app tells you which one happened.

---

## Backups: files you make, and nothing else

**Android's cloud Auto Backup is switched off** (`android:allowBackup="false"`, with explicit
exclusions in [`data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml)). Earlier
versions left it on, which meant Android could copy the app's database to your Google account; that
no longer happens.

What replaces it is under your control:

- **Me → Backup & restore → Export backup** writes one `.json` file to a place you pick with the
  system file picker. It holds your playlists, play counts, listening history, bookmarks, resume
  positions and a few display settings, plus the **file names, sizes and durations** of the media
  those refer to (that is how a restore finds the same songs on another phone). It never contains
  your media files, and it contains no absolute paths and no device identifiers.
- **Automatic backup** is off until you pick a folder. Then FastBeat writes the same kind of file
  into that folder when you leave the app, at most twice a day, and keeps the newest five. You can
  turn it off on the same screen, which also gives the folder permission back to Android.
- **Import** reads a file you pick and merges it into the app's database. It never uploads anything.

Where those files go next is up to you. If you pick a folder that your phone syncs to a cloud
service, that service will receive the file — that is your phone's sync doing it, not FastBeat, which
has no network access at all.

**Setting up a new phone from the old one** (by cable or direct Wi-Fi, Android 12+) can carry the
app's database and settings across. That is a direct device-to-device copy that does not pass through
any server.

## Crash diagnostics stay on the device

If FastBeat crashes, it writes a short note to its private storage: the time, app version, phone
model, Android version and the technical error (a stack trace). It keeps the last five. Nothing is
sent anywhere. **Me → Backup & restore → Export diagnostics** saves them, together with Android's own
record of why the app recently stopped, as a text file in a place you pick, so you can open it, read
it, and decide whether to send it to the developer. It contains no file names and no listening data.

Apps installed from Google Play also report crashes and freezes to the developer through Android
itself (Play Console "Android vitals"), if you have usage and diagnostics sharing turned on in your
Google settings. That is an Android and Google Play feature governed by your device settings; it
works without FastBeat having network access and FastBeat adds nothing to it.

---

## Children

FastBeat is a general-audience media player. It collects no data from anyone, so it collects none
from children. It contains no ads, no in-app purchases, no social features and no external links
that could lead a user somewhere else.

---

## Third parties

There are none. No analytics provider, no ad network, no third-party crash reporter, no CDN, no account system.
The libraries the app is built on — Media3, Room, Hilt, Coil, Compose — run entirely on-device here
and are listed in [`gradle/libs.versions.toml`](gradle/libs.versions.toml) if you want to check.

Because nothing is collected, there is nothing to sell, share, disclose on request, or delete at your
request — the GDPR and CCPA rights to access, portability and erasure have no data to apply to. Your
copy of the data is the only copy, and uninstalling is the deletion mechanism.

---

## Changes to this policy

Any change is a commit to this file, visible in the repository's history alongside the code change
that motivated it. If a future version ever did acquire network access, that would require removing
the manifest tripwire described above — and
[`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) carries a note saying that this file, the
README, SECURITY.md and the Play listing all have to change with it.

---

## Reporting a privacy or security problem

Privacy issues that are also security issues (data exposed to other apps, a leaked path, an exported
component) should go through [SECURITY.md](SECURITY.md) — **privately**, never in a public issue.
Anything else: ajayelika99511@gmail.com.
