package com.team10.tetris.net;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.team10.tetris.net.LocalAddresses.LocalAddress;

class LocalAddressesTest {

    @Test
    void privateLanAndRealDevicesComeFirst() {
        var ranked = LocalAddresses.rank(List.of(
                new LocalAddress("172.25.240.1", "vEthernet (WSL)"),
                new LocalAddress("100.64.1.2", "Wi-Fi"),
                new LocalAddress("192.168.0.12", "Wi-Fi")));
        assertEquals("192.168.0.12", ranked.get(0).address());
        assertEquals("100.64.1.2", ranked.get(1).address());
        assertEquals("172.25.240.1", ranked.get(2).address());
    }

    @Test
    void recognizesPrivateRanges() {
        assertTrue(LocalAddresses.isPrivateLan("192.168.1.5"));
        assertTrue(LocalAddresses.isPrivateLan("10.1.2.3"));
        assertTrue(LocalAddresses.isPrivateLan("172.16.0.1"));
        assertTrue(LocalAddresses.isPrivateLan("172.31.255.1"));
        assertFalse(LocalAddresses.isPrivateLan("172.32.0.1"));
        assertFalse(LocalAddresses.isPrivateLan("8.8.8.8"));
    }

    @Test
    void lookupReturnsIpv4WithoutLoopback() {
        for (LocalAddress address : LocalAddresses.ipv4()) {
            assertTrue(address.address().matches("\\d+\\.\\d+\\.\\d+\\.\\d+"));
            assertNotEquals("127.0.0.1", address.address());
        }
    }
}
