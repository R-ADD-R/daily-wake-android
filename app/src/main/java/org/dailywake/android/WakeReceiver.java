package org.dailywake.android;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.PowerManager;

import java.io.IOException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

public final class WakeReceiver extends BroadcastReceiver {
    private static final Executor SENDER = Executors.newSingleThreadExecutor();

    @Override public void onReceive(Context context, Intent intent) {
        if (!WakeAlarm.ACTION_SEND.equals(intent.getAction())) {
            WakeAlarm.scheduleNext(context);
            return;
        }

        long occurrence = intent.getLongExtra(WakeAlarm.EXTRA_OCCURRENCE, 0);
        if (!WakeAlarm.isEnabled(context) || occurrence <= 0
                || occurrence != WakeAlarm.scheduledAt(context)) {
            return;
        }

        long now = System.currentTimeMillis();
        // Consume the occurrence and arm tomorrow before attempting network I/O.
        WakeAlarm.clearScheduledAt(context);
        WakeAlarm.scheduleNext(context);
        if (now < occurrence) {
            return;
        }
        if (DailySchedule.isTooLate(occurrence, now)) {
            WakeAlarm.record(context, "Android 延迟超过 15 分钟，已跳过本次唤醒。");
            return;
        }

        Context app = context.getApplicationContext();
        WakeConfig config;
        try {
            config = WakeAlarm.savedConfig(app);
        } catch (IllegalArgumentException invalid) {
            WakeAlarm.record(app, invalid.getMessage());
            return;
        }

        PowerManager.WakeLock wakeLock = app.getSystemService(PowerManager.class)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "dailywake:send");
        wakeLock.setReferenceCounted(false);
        wakeLock.acquire(8000);
        PendingResult result = goAsync();
        SENDER.execute(() -> {
            try {
                WakeAlarm.record(app, LanWakeSender.send(app, config));
            } catch (IOException | RuntimeException failed) {
                WakeAlarm.record(app, "发送失败 · " + failureMessage(failed));
            } finally {
                if (wakeLock.isHeld()) {
                    wakeLock.release();
                }
                result.finish();
            }
        });
    }

    static String failureMessage(Exception error) {
        if (error instanceof SecurityException) {
            return "系统限制了局域网访问。";
        }
        return error.getMessage() != null ? error.getMessage() : "网络操作未完成。";
    }
}
