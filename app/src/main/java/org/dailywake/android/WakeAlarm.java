package org.dailywake.android;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;

import java.time.ZoneId;

final class WakeAlarm {
    static final String ACTION_SEND = "org.dailywake.android.SEND_WAKE";
    static final String EXTRA_OCCURRENCE = "occurrence";

    private static final String PREFS = "daily-wake";
    private static final String ENABLED = "enabled";
    private static final String NEXT = "next";
    private static final String MAC = "mac";
    private static final String BROADCAST = "broadcast";
    private static final String PORT = "port";
    private static final String HOUR = "hour";
    private static final String MINUTE = "minute";
    private static final String LAST_AT = "last_at";
    private static final String LAST_MESSAGE = "last_message";

    private WakeAlarm() {}

    static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static boolean hasExactPermission(Context context) {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static boolean isEnabled(Context context) {
        return preferences(context).getBoolean(ENABLED, false);
    }

    static long scheduledAt(Context context) {
        return preferences(context).getLong(NEXT, 0);
    }

    static long lastAt(Context context) {
        return preferences(context).getLong(LAST_AT, 0);
    }

    static String lastMessage(Context context) {
        return preferences(context).getString(LAST_MESSAGE, "");
    }

    static String savedMac(Context context) {
        return preferences(context).getString(MAC, "");
    }

    static String savedBroadcast(Context context) {
        return preferences(context).getString(BROADCAST, "");
    }

    static int savedPort(Context context) {
        return preferences(context).getInt(PORT, 9);
    }

    static int savedHour(Context context) {
        return preferences(context).getInt(HOUR, 7);
    }

    static int savedMinute(Context context) {
        return preferences(context).getInt(MINUTE, 30);
    }

    static WakeConfig savedConfig(Context context) {
        return WakeConfig.parse(savedMac(context), savedBroadcast(context),
                Integer.toString(savedPort(context)), savedHour(context), savedMinute(context));
    }

    static void saveAndEnable(Context context, WakeConfig config) {
        long existing = scheduledAt(context);
        preferences(context).edit()
                .putString(MAC, config.mac)
                .putString(BROADCAST, config.broadcast)
                .putInt(PORT, config.port)
                .putInt(HOUR, config.hour)
                .putInt(MINUTE, config.minute)
                .putBoolean(ENABLED, true)
                .putLong(NEXT, 0)
                .commit();
        cancel(context, existing);
        scheduleNext(context);
    }

    static void pause(Context context) {
        long existing = scheduledAt(context);
        preferences(context).edit().putBoolean(ENABLED, false).putLong(NEXT, 0).commit();
        cancel(context, existing);
    }

    static void record(Context context, String message) {
        preferences(context).edit()
                .putString(LAST_MESSAGE, message)
                .putLong(LAST_AT, System.currentTimeMillis())
                .apply();
    }

    // Activity and receiver call scheduling methods on the main thread.
    static void scheduleNext(Context context) {
        long previous = scheduledAt(context);
        if (!isEnabled(context) || !hasExactPermission(context)) {
            clearScheduledAt(context);
            cancel(context, previous);
            return;
        }
        long next = DailySchedule.next(System.currentTimeMillis(), ZoneId.systemDefault(),
                savedHour(context), savedMinute(context));
        if (next != previous) {
            cancel(context, previous);
        }
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, alarmIntent(context, next),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        try {
            context.getSystemService(AlarmManager.class)
                    .setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending);
            preferences(context).edit().putLong(NEXT, next).commit();
        } catch (SecurityException error) {
            pending.cancel();
            clearScheduledAt(context);
        }
    }

    static void clearScheduledAt(Context context) {
        preferences(context).edit().putLong(NEXT, 0).commit();
    }

    private static Intent alarmIntent(Context context, long occurrence) {
        return new Intent(context, WakeReceiver.class)
                .setAction(ACTION_SEND)
                .setData(Uri.parse("dailywake://alarm/" + occurrence))
                .putExtra(EXTRA_OCCURRENCE, occurrence);
    }

    private static void cancel(Context context, long occurrence) {
        if (occurrence <= 0) {
            return;
        }
        PendingIntent pending = PendingIntent.getBroadcast(context, 0, alarmIntent(context, occurrence),
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            context.getSystemService(AlarmManager.class).cancel(pending);
            pending.cancel();
        }
    }
}
