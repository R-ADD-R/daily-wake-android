package org.dailywake.android;

import java.util.Arrays;
import java.util.Locale;

final class MagicPacket {
    private MagicPacket() {}

    static String normalizeMac(String value) {
        String input = value.trim();
        if (!input.matches("(?i)(?:[0-9a-f]{12}|(?:[0-9a-f]{2}:){5}[0-9a-f]{2}|(?:[0-9a-f]{2}-){5}[0-9a-f]{2})")) {
            throw new IllegalArgumentException("请输入 12 位十六进制 MAC 地址，例如 12:34:56:78:9A:BC。");
        }
        String compact = input.replace(":", "").replace("-", "").toUpperCase(Locale.ROOT);
        int firstByte = Integer.parseInt(compact.substring(0, 2), 16);
        if (compact.equals("000000000000") || (firstByte & 1) != 0) {
            throw new IllegalArgumentException("请输入电脑有线网卡的单播 MAC 地址。");
        }
        StringBuilder formatted = new StringBuilder(17);
        for (int offset = 0; offset < compact.length(); offset += 2) {
            if (offset != 0) {
                formatted.append(':');
            }
            formatted.append(compact, offset, offset + 2);
        }
        return formatted.toString();
    }

    static byte[] create(String value) {
        String mac = normalizeMac(value);
        byte[] address = new byte[6];
        for (int index = 0; index < address.length; index++) {
            int offset = index * 3;
            address[index] = (byte) Integer.parseInt(mac.substring(offset, offset + 2), 16);
        }
        byte[] payload = new byte[102];
        Arrays.fill(payload, 0, address.length, (byte) 0xFF);
        for (int offset = address.length; offset < payload.length; offset += address.length) {
            System.arraycopy(address, 0, payload, offset, address.length);
        }
        return payload;
    }

    static byte[] parseIpv4(String value) {
        String[] components = value.split("\\.", -1);
        if (components.length != 4) {
            throw new IllegalArgumentException("请输入 IPv4 广播地址，或者留空自动识别。");
        }
        byte[] address = new byte[4];
        for (int index = 0; index < components.length; index++) {
            String component = components[index];
            if (!component.matches("0|[1-9][0-9]{0,2}") || Integer.parseInt(component) > 255) {
                throw new IllegalArgumentException("请输入 IPv4 广播地址，或者留空自动识别。");
            }
            address[index] = (byte) Integer.parseInt(component);
        }
        return address;
    }

    static byte[] subnetBroadcast(byte[] address, int prefixLength) {
        if (address.length != 4 || prefixLength < 1 || prefixLength > 30) {
            throw new IllegalArgumentException("当前 Wi-Fi 没有可用的 IPv4 广播网段。");
        }
        byte[] broadcast = address.clone();
        for (int index = 0; index < broadcast.length; index++) {
            int prefixBits = Math.max(0, Math.min(8, prefixLength - index * 8));
            int hostMask = (1 << (8 - prefixBits)) - 1;
            broadcast[index] = (byte) (broadcast[index] | hostMask);
        }
        return broadcast;
    }
}
