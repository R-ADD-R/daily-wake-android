package org.dailywake.android;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;

final class DailySchedule {
    static final long LATE_LIMIT_MILLIS = 15 * 60 * 1000;

    private DailySchedule() {}

    static long next(long nowMillis, ZoneId zone, int hour, int minute) {
        Instant now = Instant.ofEpochMilli(nowMillis);
        LocalDate date = now.atZone(zone).toLocalDate();
        LocalTime time = LocalTime.of(hour, minute);
        Instant today = date.atTime(time).atZone(zone).toInstant();
        return (today.isAfter(now) ? today : date.plusDays(1).atTime(time).atZone(zone).toInstant())
                .toEpochMilli();
    }

    static boolean isTooLate(long scheduledAt, long now) {
        return now - scheduledAt > LATE_LIMIT_MILLIS;
    }
}
