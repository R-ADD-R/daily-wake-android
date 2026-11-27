package org.dailywake.android;

final class WakeConfig {
    final String mac;
    final String broadcast;
    final int port;
    final int hour;
    final int minute;

    private WakeConfig(String mac, String broadcast, int port, int hour, int minute) {
        this.mac = mac;
        this.broadcast = broadcast;
        this.port = port;
        this.hour = hour;
        this.minute = minute;
    }

    static WakeConfig parse(String mac, String broadcast, String port, int hour, int minute) {
        String normalizedMac = MagicPacket.normalizeMac(mac);
        String destination = broadcast.trim();
        if (!destination.isEmpty()) {
            MagicPacket.parseIpv4(destination);
        }
        String portText = port.trim();
        if (!portText.matches("[0-9]{1,5}")) {
            throw new IllegalArgumentException("UDP 端口应在 1 到 65535 之间。");
        }
        int udpPort = Integer.parseInt(portText);
        if (udpPort < 1 || udpPort > 65535) {
            throw new IllegalArgumentException("UDP 端口应在 1 到 65535 之间。");
        }
        return new WakeConfig(normalizedMac, destination, udpPort, hour, minute);
    }
}
