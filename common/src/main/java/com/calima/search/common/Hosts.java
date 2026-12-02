package com.calima.search.common;

import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.URI;
import java.util.Collections;

/** Finds the address this machine is reachable at, so nodes need no per-machine IP configuration. */
public final class Hosts {

    private Hosts() {
    }

    /**
     * The local address used to reach {@code peerUrl}: the interface the operating system routes
     * that traffic through, which is the one the peer can call back. A UDP "connect" sends nothing.
     * Falls back to the first site-local IPv4 address, and then to the loopback address.
     */
    public static String advertisedAddress(String peerUrl) {
        try {
            URI uri = URI.create(peerUrl);
            String host = uri.getHost();
            if (host != null && !host.equals("localhost") && !host.startsWith("127.")) {
                try (DatagramSocket socket = new DatagramSocket()) {
                    socket.connect(new InetSocketAddress(InetAddress.getByName(host), uri.getPort() > 0 ? uri.getPort() : 80));
                    InetAddress local = socket.getLocalAddress();
                    if (local != null && !local.isAnyLocalAddress()) {
                        return local.getHostAddress();
                    }
                }
            } else if (host != null) {
                return "127.0.0.1";
            }
        } catch (Exception e) {
            // fall back below
        }
        try {
            for (NetworkInterface nic : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!nic.isUp() || nic.isLoopback() || nic.isVirtual()) {
                    continue;
                }
                for (InetAddress address : Collections.list(nic.getInetAddresses())) {
                    if (address.isSiteLocalAddress() && address.getAddress().length == 4) {
                        return address.getHostAddress();
                    }
                }
            }
        } catch (Exception e) {
            // fall back below
        }
        return "127.0.0.1";
    }

    public static String hostname() {
        try {
            return InetAddress.getLocalHost().getHostName();
        } catch (Exception e) {
            String env = System.getenv("COMPUTERNAME");
            return env != null ? env : "unknown-host";
        }
    }
}
