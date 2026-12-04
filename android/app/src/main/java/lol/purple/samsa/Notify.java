package lol.purple.samsa;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Build;

/** Локальные уведомления (сообщения, звонки, обновления). */
public class Notify {
    static boolean inited = false;

    public static void init(Context c) {
        if (inited) return;
        inited = true;
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
                NotificationChannel ch = new NotificationChannel("samsa", "\u0421\u0430\u043C\u0441\u0430",
                        NotificationManager.IMPORTANCE_DEFAULT);
                ch.setDescription("\u0421\u043E\u043E\u0431\u0449\u0435\u043D\u0438\u044F \u0438 \u0437\u0432\u043E\u043D\u043A\u0438");
                nm.createNotificationChannel(ch);
            }
        } catch (Exception ignored) {}
    }

    @SuppressWarnings("deprecation")
    public static void show(Context c, String title, String text) {
        try {
            init(c);
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, "samsa")
                    : new Notification.Builder(c);
            b.setSmallIcon(android.R.drawable.stat_notify_chat)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setDefaults(Notification.DEFAULT_SOUND | Notification.DEFAULT_VIBRATE);
            nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
        } catch (Exception ignored) {}
    }
}
