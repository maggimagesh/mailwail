package test.fakegmail;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Posts a Gmail-shaped notification in the background, the way Gmail does
 * when a mail arrives with the screen off. Same extras as {@link PostActivity}.
 */
public class PostReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        PostActivity.handle(context, intent);
    }
}
