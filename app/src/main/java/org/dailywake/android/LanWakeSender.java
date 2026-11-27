package org.dailywake.android;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.LinkAddress;
import android.net.LinkProperties;
import android.net.Network;
import android.net.NetworkCapabilities;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.Arrays;

final class LanWakeSender {
    private LanWakeSender() {}

    static String send(Context context, WakeConfig config) throws IOException {
        ConnectivityManager connectivity = context.getSystemService(ConnectivityManager.class);
        Network wifi = wifiNetwork(connectivity);
        if (wifi == null) {
            throw new IOException("手机未连接 Wi-Fi。");
        }
        InetAddress target = broadcastAddress(connectivity.getLinkProperties(wifi), config.broadcast);
        byte[] bytes = MagicPacket.create(config.mac);
        DatagramPacket packet = new DatagramPacket(bytes, bytes.length, target, config.port);
        try (DatagramSocket socket = new DatagramSocket()) {
            wifi.bindSocket(socket);
            socket.setBroadcast(true);
            socket.send(packet);
        }
        return "已向 " + target.getHostAddress() + ":" + config.port + " 发包";
    }

    private static Network wifiNetwork(ConnectivityManager connectivity) {
        Network active = connectivity.getActiveNetwork();
        if (isWifi(connectivity, active)) {
            return active;
        }
        for (Network network : connectivity.getAllNetworks()) {
            if (isWifi(connectivity, network)) {
                return network;
            }
        }
        return null;
    }

    private static boolean isWifi(ConnectivityManager connectivity, Network network) {
        if (network == null) {
            return false;
        }
        NetworkCapabilities capabilities = connectivity.getNetworkCapabilities(network);
        return capabilities != null
                && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN);
    }

    private static InetAddress broadcastAddress(LinkProperties link, String configured) throws IOException {
        if (link == null) {
            throw new IOException("无法读取当前 Wi-Fi 的网络地址。");
        }
        byte[] requested = configured.isEmpty() ? null : MagicPacket.parseIpv4(configured);
        if ("255.255.255.255".equals(configured)) {
            return InetAddress.getByAddress(requested);
        }
        for (LinkAddress localAddress : link.getLinkAddresses()) {
            InetAddress address = localAddress.getAddress();
            int prefix = localAddress.getPrefixLength();
            if (!(address instanceof Inet4Address) || address.isLinkLocalAddress() || prefix < 1 || prefix > 30) {
                continue;
            }
            byte[] candidate = MagicPacket.subnetBroadcast(address.getAddress(), prefix);
            if (requested == null || Arrays.equals(requested, candidate)) {
                return InetAddress.getByAddress(candidate);
            }
        }
        throw new IOException(requested == null
                ? "当前 Wi-Fi 没有可用的 IPv4 广播网段。"
                : "广播地址与当前 Wi-Fi 的网段不匹配。");
    }
}
