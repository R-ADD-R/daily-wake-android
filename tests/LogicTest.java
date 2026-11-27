package org.dailywake.android;

import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;

public final class LogicTest {
    public static void main(String[] args) {
        verifyPacket();
        verifyConfig();
        verifySchedule();
        System.out.println("WoL payload, IPv4 broadcast, input validation and daily alarm tests passed.");
    }

    private static void verifyPacket() {
        String mac = "12-34-56-78-9a-bc";
        check(MagicPacket.normalizeMac(mac).equals("12:34:56:78:9A:BC"), "Normalized MAC");
        byte[] bytes = MagicPacket.create(mac);
        check(bytes.length == 102, "Packet length");
        byte[] target = {0x12, 0x34, 0x56, 0x78, (byte) 0x9a, (byte) 0xbc};
        for (int index = 0; index < 6; index++) {
            check(bytes[index] == (byte) 0xFF, "Synchronization bytes");
        }
        for (int offset = 6; offset < bytes.length; offset += 6) {
            check(Arrays.equals(target, Arrays.copyOfRange(bytes, offset, offset + 6)), "MAC repetition");
        }
        check(Arrays.equals(MagicPacket.subnetBroadcast(MagicPacket.parseIpv4("192.0.2.106"), 24),
                MagicPacket.parseIpv4("192.0.2.255")), "/24 broadcast");
        check(Arrays.equals(MagicPacket.subnetBroadcast(MagicPacket.parseIpv4("10.42.2.10"), 23),
                MagicPacket.parseIpv4("10.42.3.255")), "/23 broadcast");
        reject(() -> MagicPacket.parseIpv4("192.0.2.256"));
        reject(() -> MagicPacket.parseIpv4("192.0.2."));
        reject(() -> MagicPacket.normalizeMac("FF:FF:FF:FF:FF:FF"));
        reject(() -> MagicPacket.normalizeMac("00:00:00:00:00:00"));
    }

    private static void verifyConfig() {
        String address = "12:34:56:78:9A:BC";
        WakeConfig automatic = WakeConfig.parse(address, "", "9", 7, 30);
        check(automatic.broadcast.isEmpty() && automatic.port == 9, "Default network inputs");
        check(WakeConfig.parse(address, "192.0.2.255", "65535", 10, 0).port == 65535,
                "Largest valid UDP port");
        reject(() -> WakeConfig.parse(address, "", "0", 7, 30));
        reject(() -> WakeConfig.parse(address, "", "65536", 7, 30));
        reject(() -> WakeConfig.parse(address, "", "9.0", 7, 30));
    }

    private static void verifySchedule() {
        ZoneId shanghai = ZoneId.of("Asia/Shanghai");
        check(DailySchedule.next(ms("2026-11-28T23:29:59Z"), shanghai, 7, 30)
                == ms("2026-11-28T23:30:00Z"), "Today before the scheduled minute");
        check(DailySchedule.next(ms("2026-11-28T23:30:00Z"), shanghai, 7, 30)
                == ms("2026-11-29T23:30:00Z"), "Tomorrow after consuming the occurrence");
        check(DailySchedule.next(ms("2026-11-30T23:31:00Z"), shanghai, 7, 30)
                == ms("2026-12-01T23:30:00Z"), "Daily rollover");
        ZoneId newYork = ZoneId.of("America/New_York");
        check(DailySchedule.next(ms("2026-03-08T06:00:00Z"), newYork, 2, 30)
                == ms("2026-03-08T07:30:00Z"), "Spring DST gap");
        check(DailySchedule.next(ms("2026-11-01T05:45:00Z"), newYork, 1, 30)
                == ms("2026-11-02T06:30:00Z"), "Fall DST: do not send twice");
        check(!DailySchedule.isTooLate(10_000, 910_000), "Within late delivery window");
        check(DailySchedule.isTooLate(10_000, 910_001), "Past late delivery window");
    }

    private static long ms(String value) {
        return Instant.parse(value).toEpochMilli();
    }

    private static void reject(Runnable test) {
        try {
            test.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Expected validation to reject invalid input.");
    }

    private static void check(boolean condition, String description) {
        if (!condition) {
            throw new AssertionError(description);
        }
    }
}
