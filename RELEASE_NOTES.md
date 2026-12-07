MailWail rings an alarm when a Gmail alert contains your words, at the volume you set on your phone. It starts with one rule, "Booking open"; set your own words in the Rules tab.

It follows your phone's sound settings: it plays at the Ring volume, and stays quiet on silent, vibrate and Do Not Disturb. To ring like a clock alarm even on silent, turn on Settings → Ring even on silent and Do Not Disturb; it then plays at your Alarm volume. MailWail never turns your volume up.

Press a volume button to silence a ringing alarm: it rings again after the time set in Settings → Ring again after (5 minutes by default) until you tap Stop.

The version now shows at the bottom of Home and Settings. Every push raises the last number (bug fixes); [minor] or [major] at the start or end of a commit's first line raises the others.

**Install**
1. Uninstall any older MailWail first (builds are signed with a test key for now).
2. Download `MailWail-*.apk` below on your Android phone and open it. Allow installing from your browser or Files app if asked.
3. Open MailWail and follow "Let's make it loud". If Android says "Restricted setting" when you turn on "Hear your Gmail": open App info, tap ⋮, choose "Allow restricted settings", then try again.
4. Run the real mail test (Settings → Real mail test) to hear it ring.

Every build passed: the logic and app tests, Android lint security checks, a source scan, an APK permission check (no internet permission), an osv.dev dependency check and a MobSF scan.
