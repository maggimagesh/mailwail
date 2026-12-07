package test.fakegmail;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Intent;
import android.os.Bundle;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;

/**
 * Posts one notification laid out like Gmail's: the sender as the title, the
 * subject as the text, and subject plus preview when expanded. The tests start
 * it with "am start", passing URL-encoded text (the shell splits on spaces).
 * With --es action cancel_all it removes every notification it posted.
 */
public class PostActivity extends Activity {
    private static final String CHANNEL = "mail";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        try {
            handle(this, getIntent());
        } finally {
            finish();
        }
    }

    /** Shared with {@link PostReceiver}, which posts the same way without opening a screen. */
    static void handle(android.content.Context context, Intent intent) {
        NotificationManager nm = context.getSystemService(NotificationManager.class);
        if (nm == null || intent == null) return;
        if ("cancel_all".equals(intent.getStringExtra("action"))) {
            nm.cancelAll();
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Mail", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setSound(null, null);
        channel.enableVibration(false);
        nm.createNotificationChannel(channel);

        String sender = decode(intent.getStringExtra("sender"));
        String subject = decode(intent.getStringExtra("subject"));
        String preview = decode(intent.getStringExtra("preview"));
        int id = intent.getIntExtra("id", 1);

        Notification n = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle(sender)
                .setContentText(subject)
                .setStyle(new Notification.BigTextStyle().bigText(preview.isEmpty() ? subject : subject + "\n" + preview))
                .setCategory(Notification.CATEGORY_EMAIL)
                .build();
        nm.notify(id, n);
    }

    private static String decode(String s) {
        if (s == null) return "";
        try {
            return URLDecoder.decode(s, "UTF-8");
        } catch (UnsupportedEncodingException | IllegalArgumentException e) {
            return s;
        }
    }
}
