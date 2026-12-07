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
import android.media.AudioManager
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
import app.mailwail.R
import app.mailwail.core.AlarmSound
import app.mailwail.core.SettingsPolicy
import app.mailwail.data.AppSettings
import app.mailwail.data.Outcome
import app.mailwail.data.Repository
import java.text.DateFormat
import java.util.Date
import kotlin.math.ceil

/**
 * Plays the alarm. It uses Android's alarm sound channel, the same one a
 * clock alarm uses, so it rings on silent and through Do Not Disturb's
 * default settings. A foreground service keeps it going with the screen off.
 */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var current: Ringing? = null
    private var savedAlarmVolume = -1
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
                } else if (current == null) {
                    // A foreground start must always show a notification, even when there is nothing to ring.
                    ServiceCompat.startForeground(
                        this, NOTIFICATION_RINGING,
                        NotificationCompat.Builder(this, MailWailApp.CHANNEL_STATUS)
                            .setSmallIcon(R.drawable.ic_stat_mailwail).setContentTitle("MailWail").setSilent(true).build(),
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
                    )
                    endService()
                }
            }
            else -> if (current == null) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun startRinging(ringing: Ringing) {
        // Must be called within seconds of the service starting.
        ServiceCompat.startForeground(
            this, NOTIFICATION_RINGING, buildNotification(ringing),
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
        )
        getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_SNOOZED)
        stopEffects(restoreVolume = false)
        current = ringing
        AlarmState.ringing(ringing)

        val pm = getSystemService(PowerManager::class.java)
        if (wakeLock == null) {
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MailWail:alarm")?.apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.acquire(LIMIT_MILLIS)

        val s = Repository.get(this).settings.value
        startSound(s)
        // A volume button press silences the alarm and it rings again after the snooze time, until Stop.
        volumeButtons = try {
            VolumeButtons(this) { handler.post { snooze() } }
        } catch (_: RuntimeException) {
            null // the ringing screen still catches volume presses
        }
        if (s.vibrate) startVibration()
        if (s.torch) startTorch()
        handler.removeCallbacks(autoStop)
        handler.postDelayed(autoStop, if (s.ringUntilStopped) LIMIT_MILLIS else SettingsPolicy.AUTO_STOP_MINUTES * 60_000L)
    }

    private val autoStop = Runnable { finish(Outcome.MISSED) }

    // ---- sound ----

    private fun startSound(s: AppSettings) {
        val audio = getSystemService(AudioManager::class.java)
        if (!s.ringOnSilent && audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        if (s.ringOnSilent && audio != null) raiseAlarmVolume(audio, s.volume)

        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val mp = createPlayer(soundUri(s.sound), attrs) ?: createPlayer(rawUri(R.raw.siren), attrs) ?: return
        player = mp
        soundStartedAt = System.currentTimeMillis()
        val level = if (s.ringOnSilent) 1f else s.volume / 100f
        if (s.startSoft) {
            mp.setVolume(SettingsPolicy.rampVolume(0) * level, SettingsPolicy.rampVolume(0) * level)
            handler.post(object : Runnable {
                override fun run() {
                    val p = player ?: return
                    val v = SettingsPolicy.rampVolume(System.currentTimeMillis() - soundStartedAt) * level
                    try { p.setVolume(v, v) } catch (_: IllegalStateException) { return }
                    if (v < level) handler.postDelayed(this, 1_000L)
                }
            })
        } else {
            mp.setVolume(level, level)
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

    private fun raiseAlarmVolume(audio: AudioManager, percent: Int) {
        try {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            val target = ceil(max * percent / 100.0).toInt().coerceIn(1, max)
            val now = audio.getStreamVolume(AudioManager.STREAM_ALARM)
            if (now != target) {
                if (savedAlarmVolume < 0) savedAlarmVolume = now
                audio.setStreamVolume(AudioManager.STREAM_ALARM, target, 0)
            }
        } catch (_: SecurityException) {
            // Some Do Not Disturb modes refuse volume changes; the alarm still plays.
        }
    }

    private fun restoreAlarmVolume() {
        if (savedAlarmVolume < 0) return
        try {
            getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, savedAlarmVolume, 0)
        } catch (_: SecurityException) {
        }
        savedAlarmVolume = -1
    }

    private fun releasePlayer() {
        player?.let {
            try { it.stop() } catch (_: IllegalStateException) {}
            it.release()
        }
        player = null
    }

    // ---- vibration ----

    @Suppress("DEPRECATION")
    private fun startVibration() {
        val v = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            getSystemService(Vibrator::class.java)
        } ?: return
        if (!v.hasVibrator()) return
        vibrator = v
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 800, 400), 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
        } else {
            v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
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

    private fun stopEffects(restoreVolume: Boolean) {
        handler.removeCallbacksAndMessages(null)
        volumeButtons?.release()
        volumeButtons = null
        releasePlayer()
        vibrator?.cancel()
        vibrator = null
        stopTorch()
        if (restoreVolume) restoreAlarmVolume()
    }

    private fun finish(outcome: Outcome) {
        val r = current
        stopEffects(restoreVolume = true)
        if (r != null) Repository.get(this).setOutcome(r.historyId, outcome)
        current = null
        AlarmState.clear()
        endService()
    }

    private fun snooze() {
        val r = current ?: run { endService(); return }
        stopEffects(restoreVolume = true)
        val minutes = Repository.get(this).settings.value.snoozeMinutes
        val at = System.currentTimeMillis() + minutes * 60_000L
        AlarmController.scheduleAt(this, at, r)
        Repository.get(this).setOutcome(r.historyId, Outcome.SNOOZED)
        current = null
        AlarmState.snoozed(at)
        postSnoozedNotification(r, at)
        endService()
    }

    private fun endService() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        wakeLock?.let { if (it.isHeld) it.release() }
        stopSelf()
    }

    override fun onDestroy() {
        stopEffects(restoreVolume = true)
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
            .setSilent(true)
            .setColor(0xFF00B5EF.toInt())
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .addAction(0, "Stop", stop)
            .addAction(0, "Snooze $minutes min", snooze)
            .build()
    }

    private fun postSnoozedNotification(r: Ringing, at: Long) {
        val cancel = PendingIntent.getBroadcast(
            this, 3,
            r.putInto(Intent(this, AlarmReceiver::class.java).setAction(AlarmReceiver.ACTION_CANCEL_SNOOZE)),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val time = DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(at))
        val n = NotificationCompat.Builder(this, MailWailApp.CHANNEL_STATUS)
            .setSmallIcon(R.drawable.ic_stat_mailwail)
            .setContentTitle("Snoozed until $time")
            .setContentText(r.ruleName)
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, "Stop alarm", cancel)
            .build()
        try {
            getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_SNOOZED, n)
        } catch (_: SecurityException) {
        }
    }

    companion object {
        const val NOTIFICATION_RINGING = 1
        const val NOTIFICATION_SNOOZED = 2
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
