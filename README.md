# MailWail

An Android app that rings a loud alarm when a Gmail alert mentions the words you pick (by default **doomsday booking**). It rings at midnight, on silent, through Do Not Disturb and over the lock screen.

## How it works
MailWail reads Gmail's notifications on the phone (Android's notification access). When a subject or preview matches one of your rules, it rings with Android's alarm sound channel until you tap Stop or Snooze.

## Privacy
- No internet permission: the app cannot send anything anywhere.
- Reads only notifications from Gmail (`com.google.android.gm` and Gmail Go).
- Keeps only your rules, settings and 7 days of alarm history, in app-private storage with backup turned off.
- The only links are the maker's GitHub and LinkedIn profiles in the footer, which open in the browser.

## Install
1. Download the latest `MailWail-*.apk` from this repository's Releases on the phone and open it.
2. Follow the setup screen. If Android says **Restricted setting**: App info → ⋮ → **Allow restricted settings**, then turn on notification access again.
3. Run **Real mail test**.

## Build and checks
Every push runs `.github/workflows/build.yml`:
- `tools/security/scan_sources.py`: no networking, code loading, logging or string-built SQL in the source.
- Core logic tests (`core/`) and app tests with Robolectric (`app/src/test`), including SQL-injection, ReDoS and link tests.
- Android lint with security checks as errors.
- `tools/security/check_apk.py`: permission allowlist, no INTERNET, only the launcher exported, backup off, no network APIs in the compiled code.
- `tools/security/osv_check.py`: every shipped library checked on osv.dev.
- MobSF static scan.

Made by Magesh · [GitHub](https://github.com/maggimagesh) · [LinkedIn](https://www.linkedin.com/in/magesh-kumar-a-t-35782b184/)
