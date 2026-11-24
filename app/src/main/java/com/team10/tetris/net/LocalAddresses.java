package com.team10.tetris.net;

import java.net.Inet4Address;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * 이 PC의 IPv4 주소 조회. P2P 서버 화면에서 상대에게 알려 줄 주소를 보여 줄 때 쓴다.
 *
 * <p>여러 장치가 있으면 같은 공유기에서 쓰는 사설 주소(192.168.x, 10.x, 172.16~31.x)와
 * 실제 랜·와이파이 장치를 앞에 둔다. 가상 장치(Hyper-V, VirtualBox 등)는 뒤로 보낸다.
 */
public final class LocalAddresses {

    /** 주소와 장치 이름. */
    public record LocalAddress(String address, String deviceName) {
    }

    private static final List<String> VIRTUAL_HINTS = List.of(
            "virtual", "vethernet", "vmware", "hyper-v", "wsl", "docker", "loopback", "tap", "tunnel", "vpn");

    private LocalAddresses() {
    }

    /** 켜져 있는 장치의 IPv4 주소. 조회할 수 없으면 빈 목록. */
    public static List<LocalAddress> ipv4() {
        List<LocalAddress> found = new ArrayList<>();
        try {
            for (NetworkInterface device : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!device.isUp() || device.isLoopback() || device.isVirtual()) continue;
                for (var address : Collections.list(device.getInetAddresses())) {
                    if (address instanceof Inet4Address) {
                        found.add(new LocalAddress(address.getHostAddress(), device.getDisplayName()));
                    }
                }
            }
        } catch (SocketException e) {
            return List.of();
        }
        return rank(found);
    }

    /** 상대에게 알려 줄 가능성이 높은 순서로 정렬한다. */
    static List<LocalAddress> rank(List<LocalAddress> addresses) {
        return addresses.stream()
                .sorted(Comparator.comparingInt(LocalAddresses::score))
                .toList();
    }

    private static int score(LocalAddress address) {
        int score = 0;
        if (!isPrivateLan(address.address())) score += 2;
        String name = address.deviceName() == null ? "" : address.deviceName().toLowerCase(Locale.ROOT);
        if (VIRTUAL_HINTS.stream().anyMatch(name::contains)) score += 4;
        return score;
    }

    static boolean isPrivateLan(String address) {
        if (address.startsWith("192.168.") || address.startsWith("10.")) return true;
        if (!address.startsWith("172.")) return false;
        String[] parts = address.split("\\.");
        if (parts.length < 2) return false;
        try {
            int second = Integer.parseInt(parts[1]);
            return second >= 16 && second <= 31;
        } catch (NumberFormatException e) {
            return false;
        }
    }
}
