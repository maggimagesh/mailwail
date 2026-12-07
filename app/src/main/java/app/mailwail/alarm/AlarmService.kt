package app.mailwail.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.mailwail.MailWailApp
import app.mailwail.MainActivity
import app.mailwail.R
import app.mailwail.core.AlarmSound
import app.mailwail.core.SettingsPolicy
import app.mailwail.data.AppSettings
import app.mailwail.data.Outcome
import app.mailwail.data.Repository

/**
 * Plays the alarm. It never changes the phone's volume: by default it plays
 * on the Ring volume and stays quiet when the phone is on silent, vibrate or
 * Do Not Disturb. With "Ring even on silent" on, it plays on the Alarm
 * volume, like a clock alarm. A foreground service keeps it going with the
 * screen off.
 */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var current: Ringing? = null
    private var torchCameraId: String? = null
    private var torchOn = false
    private var soundStartedAt = 0L
    private var volumeButtons: VolumeButtons? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> finish(Outcome.STOPPED)
            ACTION_SNOOZE -> snooze()
            ACTION_RING -> {
                val ringing = Ringing.from(intent)
                if (ringing != null) {
                    startRinging(ringing)
                } else {
                    // A foreground start must always show a notification, even when there is nothing to ring.
                    satisfyForegroundStart()
                    if (current == null) endService()
                }
            }
            else -> if (current == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(ringing: Ringing) {
        val s = Repository.get(this).settings.value
        val plan = PhoneSound.plan(this, s)
        if (plan.isQuiet) {
            showQuietly(ringing)
            return
        }
        // Must be called within seconds of the service starting.
        ServiceCompat.startForeground(this, NOTIFICATION_RINGING, buildNotification(ringing), fgsType())
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_SNOOZED)
        replaceEarlierAlarms(ringing)
        stopEffects()
        current = ringing
        AlarmState.ringing(ringing)

        val pm = getSystemService(PowerManager::class.java)
        if (wakeLock == null) {
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MailWail:alarm")?.apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.acquire(LIMIT_MILLIS)

        if (plan.playSound) startSound(s, plan.useAlarmVolume)
        // A volume button press silences the alarm and it rings again after the snooze time, until Stop.
        volumeButtons = try {
            VolumeButtons(this) { handler.post { snooze() } }
        } catch (_: RuntimeException) {
            null // the ringing screen still catches volume presses
        }
        if (plan.vibrate) startVibration(plan.useAlarmVolume)
        if (s.torch) startTorch()
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, if (s.ringUntilStopped) LIMIT_MILLIS else SettingsPolicy.AUTO_STOP_MINUTES * 60_000L)
    }

    private val autoStop = Runnable { finish(Outcome.MISSED) }

    /**
     * Only one alarm rings at a time. A new one takes over from an alarm that
     * is still ringing or snoozed, and the history says so.
     */
    private fun replaceEarlierAlarms(next: Ringing) {
        val repo = Repository.get(this)
        current?.let { if (it.historyId != next.historyId) repo.setOutcome(it.historyId, Outcome.REPLACED) }
        SnoozeStore.load(this)?.let { snoozed ->
            if (snoozed.ringing.historyId != next.historyId) {
                AlarmController.cancelScheduled(this)
                repo.setOutcome(snoozed.ringing.historyId, Outcome.REPLACED)
            }
        }
        SnoozeStore.clear(this)
    }

    /**
     * The phone is on silent, vibrate (with Vibrate off) or Do Not Disturb, so
     * the alarm may make no sound and no vibration. MailWail then posts a quiet
     * notification only: no ringing screen, no screen turning on, and the
     * volume buttons keep working as usual. An alarm already ringing is left alone.
     */
    private fun showQuietly(r: Ringing) {
        val ringingNow = current
        satisfyForegroundStart()
        postQuietNotice(r)
        Repository.get(this).setOutcome(r.historyId, Outcome.QUIET)

        var snoozed = SnoozeStore.load(this)
        if (snoozed != null && snoozed.ringing.historyId == r.historyId) {
            // This was that snooze ending.
            SnoozeStore.clear(this)
            getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_SNOOZED)
            snoozed = null
        } else if (snoozed != null) {
            // Another alarm is still snoozed: make sure it still rings later.
            AlarmController.scheduleAt(this, maxOf(snoozed.atMillis, System.currentTimeMillis() + 1_000L), snoozed.ringing)
        }
        when {
            ringingNow != null -> AlarmState.ringing(ringingNow)
            snoozed != null -> AlarmState.snoozed(snoozed.atMillis)
            else -> AlarmState.clear()
        }
        if (ringingNow == null) endService()
    }

    /** Every foreground start must post a notification: the ringing one if an alarm rings, else a brief placeholder. */
    private fun satisfyForegroundStart() {
        val n = current?.let { buildNotification(it) }
            ?: NotificationCompat.Builder(this, MailWailApp.CHANNEL_STATUS)
                .setSmallIcon(R.drawable.ic_stat_mailwail).setContentTitle("MailWail").setSilent(true).build()
        ServiceCompat.startForeground(this, NOTIFICATION_RINGING, n, fgsType())
    }

    private fun fgsType() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0

    // ---- sound ----

    /** Plays at the phone's own volume (Alarm or Ring); MailWail never raises it. */
    private fun startSound(s: AppSettings, useAlarmVolume: Boolean) {
        val attrs = AudioAttributes.Builder()
            .setUsage(if (useAlarmVolume) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val mp = createPlayer(soundUri(s.sound), attrs) ?: createPlayer(rawUri(R.raw.siren), attrs) ?: return
        player = mp
        soundStartedAt = System.currentTimeMillis()
        // 1.0 is the phone's own volume; "Start soft" only goes below it, never above.
        if (s.startSoft) {
            mp.setVolume(SettingsPolicy.rampVolume(0), SettingsPolicy.rampVolume(0))
            handler.post(object : Runnable {
                override fun run() {
                    val p = player ?: return
                    val v = SettingsPolicy.rampVolume(System.currentTimeMillis() - soundStartedAt)
                    try { p.setVolume(v, v) } catch (_: IllegalStateException) { return }
                    if (v < 1f) handler.postDelayed(this, 1_000L)
                }
            })
        } else {
            mp.setVolume(1f, 1f)
        }
        try { mp.start() } catch (_: IllegalStateException) { releasePlayer() }
    }

    private fun createPlayer(uri: Uri?, attrs: AudioAttributes): MediaPlayer? {
        if (uri == null) return null
        val mp = MediaPlayer()
        return try {
            mp.setAudioAttributes(attrs)
            mp.setDataSource(this, uri)
            mp.isLooping = true
            mp.prepare()
            mp
        } catch (_: Exception) {
            mp.release()
            null
        }
    }

    private fun soundUri(sound: AlarmSound): Uri? = when (sound) {
        AlarmSound.SIREN -> rawUri(R.raw.siren)
        AlarmSound.AIR_HORN -> rawUri(R.raw.air_horn)
        AlarmSound.ROOSTER -> rawUri(R.raw.rooster)
        AlarmSound.PHONE -> try {
            RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun rawUri(id: Int): Uri = Uri.parse("android.resource://$packageName/$id")

    private fun releasePlayer() {
        player?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        player = null
    }

    // ---- vibration ----

    @Suppress("DEPRECATION")
    private fun startVibration(useAlarmVolume: Boolean) {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        } ?: return
        if (!v.hasVibrator()) return
        vibrator = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val usage = if (useAlarmVolume) VibrationAttributes.USAGE_ALARM else VibrationAttributes.USAGE_RINGTONE
            v.vibrate(effect, VibrationAttributes.createForUsage(usage))
        } else {
            val usage = if (useAlarmVolume) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION_RINGTONE
            v.vibrate(effect, AudioAttributes.Builder().setUsage(usage).build())
        }
    }

    // ---- torch ----

    private val torchBlink = object : Runnable {
        override fun run() {
            val id = torchCameraId ?: return
            torchOn = !torchOn
            try {
                getSystemService(CameraManager::class.java)?.setTorchMode(id, torchOn)
            } catch (_: Exception) {
                torchCameraId = null
                return
            }
            handler.postDelayed(this, 400L)
        }
    }

    private fun startTorch() {
        val cm = getSystemService(CameraManager::class.java) ?: return
        torchCameraId = try {
            cm.cameraIdList.firstOrNull { id ->
                cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        } catch (_: Exception) {
            null
        }
        if (torchCameraId != null) handler.post(torchBlink)
    }

    private fun stopTorch() {
        handler.removeCallbacks(torchBlink)
        val id = torchCameraId ?: return
        try {
            getSystemService(CameraManager::class.java)?.setTorchMode(id, false)
        } catch (_: Exception) {
        }
        torchOn = false
        torchCameraId = null
    }

    // ---- stop and snooze ----

    private fun stopEffects() {
        handler.removeCallbacksAndMessages(null)
        volumeButtons?.release()
        volumeButtons = null
        releasePlayer()
        vibrator?.cancel()
        vibrator = null
        stopTorch()
    }

    private fun finish(outcome: Outcome) {
        val r = current
        stopEffects()
        if (r != null) Repository.get(this).setOutcome(r.historyId, outcome)
        current = null
        AlarmState.clear()
        endService()
    }

    private fun snooze() {
        val r = current ?: run { endService(); return }
        stopEffects()
        val minutes = Repository.get(this).settings.value.snoozeMinutes
        val at = System.currentTimeMillis() + minutes * 60_000L
        SnoozeStore.save(this, at, r)
        AlarmController.scheduleAt(this, at, r)
        Repository.get(this).setOutcome(r.historyId, Outcome.SNOOZED)
        current = null
        AlarmState.snoozed(at)
        AlarmController.showSnoozedNotice(this, r, at)
        endService()
    }

    private fun endService() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        wakeLock?.let { if (it.isHeld) it.release() }
        stopSelf()
    }

    override fun onDestroy() {
        stopEffects()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    // ---- notifications ----

    private fun buildNotification(r: Ringing): Notification {
        val full = PendingIntent.getActivity(
            this, 0, Intent(this, RingingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stop = PendingIntent.getService(this, 1, stopIntent(this), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = PendingIntent.getService(this, 2, snoozeIntent(this), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val minutes = Repository.get(this).settings.value.snoozeMinutes
        return NotificationCompat.Builder(this, MailWailApp.CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_stat_mailwail)
            .setContentTitle("${r.ruleName}!")
            .setContentText(r.subject.ifBlank { "A mail fits your rule" })
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            // No setSilent here: it files the notification in a "silent" group whose alert rule makes
            // Android skip the ringing screen and the banner. The alarm channel has no sound of its own.
            .setOnlyAlertOnce(true)
            .setColor(0xFF00B5EF.toInt())
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, "Stop", stop)
            .addAction(0, "Snooze $minutes min", snooze)
            .build()
    }

    private fun postQuietNotice(r: Ringing) {
        val open = PendingIntent.getActivity(
            this, 4, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val why = "Your phone is on silent or Do Not Disturb, so MailWail didn't ring."
        val n = NotificationCompat.Builder(this, MailWailApp.CHANNEL_QUIET)
            .setSmallIcon(R.drawable.ic_stat_mailwail)
            .setContentTitle(r.ruleName)
            .setContentText(r.subject.ifBlank { why })
            .setStyle(NotificationCompat.BigTextStyle().bigText(listOf(r.subject, why).filter { it.isNotBlank() }.joinToString("\n")))
            .setCategory(NotificationCompat.CATEGORY_EMAIL)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFF00B5EF.toInt())
            .setSilent(true)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        try {
            getSystemService(NotificationManager::class.java)?.notify(quietNoticeId(r), n)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val NOTIFICATION_RINGING = 1
        const val NOTIFICATION_SNOOZED = 2
        private const val NOTIFICATION_QUIET_BASE = 1_000

        /** Each quiet alert keeps its own notification, so two mails on silent both show. */
        internal fun quietNoticeId(r: Ringing): Int = NOTIFICATION_QUIET_BASE + (r.historyId % 100_000).toInt()
        private const val LIMIT_MILLIS = 60 * 60_000L // never ring for more than an hour
        private const val ACTION_RING = "app.mailwail.action.SERVICE_RING"
        private const val ACTION_STOP = "app.mailwail.action.SERVICE_STOP"
        private const val ACTION_SNOOZE = "app.mailwail.action.SERVICE_SNOOZE"

        fun ringIntent(context: Context, r: Ringing): Intent =
            r.putInto(Intent(context, AlarmService::class.java).setAction(ACTION_RING))

        fun stopIntent(context: Context): Intent = Intent(context, AlarmService::class.java).setAction(ACTION_STOP)
        fun snoozeIntent(context: Context): Intent = Intent(context, AlarmService::class.java).setAction(ACTION_SNOOZE)
    }
}
