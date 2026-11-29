package com.freshpantry.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class ReminderReceiver extends BroadcastReceiver {
    private static final String CHECK = "com.freshpantry.app.CHECK_EXPIRATIONS";
    private static final String CHANNEL = "food_expiration";
    private static final int ALARM_ID = 4102;
    private static final int NOTICE_ID = 4103;
    private static final int ALARM_FLAGS = PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT;
    private static final LocalTime EVENING = LocalTime.of(19, 0);
    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor();

    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_TIME_CHANGED.equals(action)
                || Intent.ACTION_TIMEZONE_CHANGED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            schedule(context);
            return;
        }
        if (!CHECK.equals(action)) return;

        Context app = context.getApplicationContext();
        PendingResult pending = goAsync();
        WORKER.execute(() -> {
            try {
                PantryStore store = PantryStore.get(app);
                synchronized (store) {
                    if (store.remindersEnabled()) {
                        schedule(app);
                        showDueToday(app, store);
                    }
                }
            } catch (RuntimeException error) {
                Log.w("PantryReminders", "Could not refresh expiry reminders", error);
            } finally {
                pending.finish();
            }
        });
    }

    public static void ensureScheduled(Context context) {
        PantryStore store = PantryStore.get(context);
        synchronized (store) {
            if (store.remindersEnabled() && alarm(context, PendingIntent.FLAG_NO_CREATE) == null) schedule(context);
        }
    }

    public static void schedule(Context context) {
        PantryStore store = PantryStore.get(context);
        synchronized (store) {
            if (!store.remindersEnabled()) {
                cancel(context);
                return;
            }
            AlarmManager manager = context.getSystemService(AlarmManager.class);
            if (manager == null) return;
            long when = nextAlarm(ZonedDateTime.now()).toInstant().toEpochMilli();
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, alarm(context, 0));
        }
    }

    static ZonedDateTime nextAlarm(ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        ZonedDateTime evening = ZonedDateTime.of(today, EVENING, now.getZone());
        return evening.isAfter(now) ? evening : ZonedDateTime.of(today.plusDays(1), EVENING, now.getZone());
    }

    static void cancel(Context context) {
        PendingIntent trigger = alarm(context, PendingIntent.FLAG_NO_CREATE);
        AlarmManager manager = context.getSystemService(AlarmManager.class);
        if (trigger != null) {
            if (manager != null) manager.cancel(trigger);
            trigger.cancel();
        }
        clearNotification(context);
    }

    static void clearNotification(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) manager.cancel(NOTICE_ID);
    }

    private static PendingIntent alarm(Context context, int flags) {
        Intent intent = new Intent(context, ReminderReceiver.class).setAction(CHECK);
        return PendingIntent.getBroadcast(context, ALARM_ID, intent, ALARM_FLAGS | flags);
    }

    private static void showDueToday(Context context, PantryStore store) {
        LocalDate today = LocalDate.now();
        if (store.notificationAlreadySent(today)) return;
        if (Build.VERSION.SDK_INT >= 33
                && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) return;

        List<PantryStore.Food> due = store.foodsDueBy(today.plusDays(1));
        if (due.isEmpty()) return;
        NotificationChannel channel = new NotificationChannel(CHANNEL, "食材到期提醒", NotificationManager.IMPORTANCE_DEFAULT);
        channel.setDescription("提醒留意已过期、今天到期或明天到期的食材。");
        channel.setSound(null, null);
        channel.enableVibration(false);
        manager.createNotificationChannel(channel);
        NotificationChannel configuredChannel = manager.getNotificationChannel(CHANNEL);
        if (configuredChannel != null && configuredChannel.getImportance() == NotificationManager.IMPORTANCE_NONE) return;

        List<String> names = new ArrayList<>();
        for (int index = 0; index < Math.min(due.size(), 2); index++) names.add(due.get(index).name);
        String body = String.join("、", names) + (due.size() > 2 ? "等" : "") + "，共 " + due.size() + " 项食材待查看。";
        Notification.Builder notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_pantry_notification)
                .setContentTitle("查看快到期的食材")
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true)
                .setAutoCancel(true);
        Intent open = context.getPackageManager().getLaunchIntentForPackage(context.getPackageName());
        if (open != null) {
            notification.setContentIntent(PendingIntent.getActivity(context, NOTICE_ID, open, PendingIntent.FLAG_IMMUTABLE));
        }
        manager.notify(NOTICE_ID, notification.build());
        store.markNotificationSent(today);
    }
}
