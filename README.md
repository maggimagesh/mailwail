# MailWail

An Android app that rings a loud alarm when a Gmail alert contains the words you choose. It rings over the lock screen at the volume you set on your phone, so you never miss the mail you are waiting for.

Out of the box it has one rule, **Booking open**, which rings for a mail such as "Show Name bookings open at Venue Name". Change it to anything you like.

## Install
1. On your Android phone, open this repository's **Releases**, download the latest `MailWail-*.apk` and open it. Allow installs from your browser or Files app if Android asks.
2. If you have an older MailWail installed, uninstall it first. Builds are signed with a test key for now, so Android won't install a new one over an old one.
3. Open MailWail and work through **Let's make it loud**. Tap **Allow** on each switch, turn it on in the screen Android opens, then come back.
4. If Android says **Restricted setting** when you turn on "Hear your Gmail": open App info, tap ⋮ at the top right, choose **Allow restricted settings**, then turn it on again.
5. Also make sure Gmail itself shows notifications: in Gmail, Settings → your account → Notifications → **All**.

## Set your own keywords
1. Open the **Rules** tab.
2. Change the **Booking open** rule, or tap **New rule**. The pencil renames a rule; the bin deletes it.
3. Type a word in **Add a word** (for example `concert`) and tap **+**. Add as many as you need; tap a word's ✕ to remove it.
4. Under **Ring when the mail has**, choose **All words** (every word must appear) or **Any word** (one is enough).
5. Under **Look in**, choose where to look: subject, preview or sender.
6. Type a sample subject in **Try a subject line** to see straight away whether it would ring.
7. Use the switch on a rule to turn it off without deleting it.

Words match from the start of a word and ignore case, accents and punctuation, so `booking` also matches "Bookings" but not "rebooking".

## How loud it rings
MailWail never changes your phone's volume.
- **Normally** it plays at your phone's **Ring volume**. 50% plays at 50% and 0% is silent. On silent, vibrate or Do Not Disturb it makes no sound (on vibrate it only vibrates). When it may neither ring nor vibrate, it shows a quiet notification instead: no ringing screen, the screen stays off, and your volume buttons work as usual.
- **Settings → Ring even on silent and Do Not Disturb** (off by default) makes it ring like a clock alarm instead, at your phone's **Alarm volume**. Turn it on for nights when you must not miss the mail.
- To set either volume, press a volume button when nothing is ringing, then tap the settings dots on the volume bar to see the Ring and Alarm sliders. While MailWail is ringing, a volume button silences it instead.

## When it rings
- **Stop** (in the ringing screen, the notification or Home) ends the alarm.
- **A volume button**, or **Snooze**, silences it. It rings again after the time you pick in **Settings → Ring again after** (1, 2, 5, 10 or 15 minutes; 5 by default), and keeps coming back until you tap Stop. A snooze survives a phone restart.
- One alarm rings at a time: a new matching mail takes over from one that is ringing or snoozed, and the history says so.

## Run the real mail test
1. Open **Settings → Real mail test** (or the last step of setup).
2. Send yourself a mail with the subject shown on screen. It is built from your first rule, for example "Booking open test". Tap the copy button to copy it.
3. Tap **I've sent it, start waiting** and lock the phone.
4. MailWail should ring within a minute of the mail arriving. If it doesn't, the screen tells you whether Gmail's alert reached MailWail and lists the fixes to try. Gmail sometimes stays quiet for mail you send to yourself, so sending from another address helps.

**Test alarm** on Home rings straight away, without a mail, to check the sound and the lock screen. On silent or Do Not Disturb it says so and only shows the quiet notification.

If Home says the phone cut MailWail off from Gmail alerts, tap it to reconnect. If that keeps happening, turn MailWail's notification access off and on, and leave it out of battery saving.

## Privacy
- No internet permission: the app cannot send anything anywhere.
- Reads only notifications from Gmail (`com.google.android.gm` and Gmail Go).
- Keeps only your rules, settings and 7 days of alarm history, in app-private storage with backup turned off.
- The only links are the maker's GitHub and LinkedIn profiles in the footer, which open in your browser.

## Build and checks
Every push runs `.github/workflows/build.yml`:
- `tools/security/scan_sources.py`: no networking, code loading, logging or string-built SQL in the source, and no web addresses except the two profile links.
- Core logic tests (`core/`) and app tests with Robolectric (`app/src/test`), including SQL-injection, ReDoS and link tests.
- Android lint, with security checks treated as errors.
- `tools/security/check_apk.py`: permission allowlist, no INTERNET, only the launcher screen and the restart receiver exported (the receiver listens only to Android's own restart and update broadcasts), backup off, no network calls in the compiled code.
- `tools/security/osv_check.py`: every library shipped in the app checked against osv.dev.
- A MobSF static scan.

A passing build on `main` publishes the APK as a GitHub release.

## Version numbers
Versions are `major.minor.patch`, and every build picks its own number with `tools/version.py`, so nobody edits it by hand:
- **Every push** to `main` raises the last number, for bug fixes and small changes: 1.0.10 → 1.0.11.
- **`[minor]`** in a commit's first line raises the middle number, for new features: 1.0.11 → 1.1.0.
- **`[major]`** in a commit's first line raises the first number, for big changes: 1.1.0 → 2.0.0.
- The tag must stand on its own, like `[minor] Add a dark theme`, so a line that only mentions tags doesn't count. If a push has several commits, the biggest tag among them wins.
- You can also open **Actions → Build, test and release → Run workflow** and pick patch, minor or major.

The starting point is the highest release tag so far. Android's hidden version code is worked out from the version (major × 1,000,000 + minor × 1,000 + patch), so it always goes up and every new APK installs as an update. The version shows at the bottom of Home and Settings. Old releases are kept.

Made by Magesh · [GitHub](https://github.com/maggimagesh) · [LinkedIn](https://www.linkedin.com/in/magesh-kumar-a-t-35782b184/)
