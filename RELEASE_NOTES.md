MailWail rings an alarm when a Gmail alert contains your words, at the volume you set on your phone. It starts with one rule, "Booking open"; set your own words in the Rules tab.

It follows your phone's sound settings: it plays at the Ring volume, and stays quiet on silent, vibrate and Do Not Disturb. To ring like a clock alarm even on silent, turn on Settings → Ring even on silent and Do Not Disturb; it then plays at your Alarm volume. MailWail never turns your volume up.

Press a volume button to silence a ringing alarm: it rings again after the time set in Settings → Ring again after (5 minutes by default) until you tap Stop.

**Fixed in 2.0.3**
- A matching mail now shows the full ringing screen over the lock screen and the pop-up banner again. Before, only the sound played.
- The Test alarm button on Home now has a name screen readers can read out.

**Fixed in 2.0.2**
- On silent, vibrate (with Vibrate off) or Do Not Disturb, a matching mail now shows a quiet notification only. The ringing screen no longer lights up, and the volume buttons keep working.
- If the phone cuts MailWail off from Gmail alerts, it asks to reconnect, and Home shows it with a tap to reconnect.
- A snoozed alarm now rings again after a phone restart.
- Stop on Home now also ends a snoozed alarm and its notification.
- A new alarm that takes over from a ringing or snoozed one is marked in the history, and stopping it no longer cancels the other by surprise.
- A short subject no longer hides a longer, different mail for 30 minutes.
- Home no longer says "Rings loud, even at midnight".

The version shows at the bottom of Home and Settings. Every push raises the last number (bug fixes).

**Install**
1. Uninstall any older MailWail first (builds are signed with a test key for now).
2. Download `MailWail-*.apk` below on your Android phone and open it. Allow installing from your browser or Files app if asked.
3. Open MailWail and follow "Let's make it loud". If Android says "Restricted setting" when you turn on "Hear your Gmail": open App info, tap ⋮, choose "Allow restricted settings", then try again.
4. Run the real mail test (Settings → Real mail test) to hear it ring.

Every build passed: the logic and app tests, Android lint security checks, a source scan, an APK permission check (no internet permission), an osv.dev dependency check, a MobSF scan, and 23 tests on an Android 15 emulator: setup, ringing at the Ring volume, Stop, the volume button, snooze, silent, vibrate, Do Not Disturb, Ring even on silent, and a snooze surviving a restart.
