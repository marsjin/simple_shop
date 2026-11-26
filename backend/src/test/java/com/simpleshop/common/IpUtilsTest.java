package com.simpleshop.common;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IpUtilsTest {

    @Test
    void normalizeIpv6LoopbackToIpv4() {
        assertEquals("127.0.0.1", IpUtils.normalize("::1"));
        assertEquals("127.0.0.1", IpUtils.normalize("0:0:0:0:0:0:0:1"));
    }

    @Test
    void normalizeIpv4MappedAddress() {
        assertEquals("192.168.1.10", IpUtils.normalize("::ffff:192.168.1.10"));
    }

    @Test
    void normalizeStripsBracketsAndZone() {
        assertEquals("fe80::1", IpUtils.normalize("[fe80::1]"));
        assertEquals("fe80::1", IpUtils.normalize("fe80::1%en0"));
    }

    @Test
    void isIpv4Validation() {
        assertTrue(IpUtils.isIpv4("127.0.0.1"));
        assertTrue(IpUtils.isIpv4("255.255.255.255"));
        assertFalse(IpUtils.isIpv4("256.0.0.1"));
        assertFalse(IpUtils.isIpv4("::1"));
        assertFalse(IpUtils.isIpv4("1.2.3"));
    }

    @Test
    void clientIpPrefersIpv4InForwardedHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "2001:db8::1, 10.0.0.8");
        assertEquals("10.0.0.8", IpUtils.clientIp(request));
    }

    @Test
    void clientIpUsesForwardedFirstWhenNoIpv4() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Forwarded-For", "2001:db8::1, 2001:db8::2");
        assertEquals("2001:db8::1", IpUtils.clientIp(request));
    }

    @Test
    void clientIpFallsBackToRemoteAddr() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("0:0:0:0:0:0:0:1");
        assertEquals("127.0.0.1", IpUtils.clientIp(request));
    }

    @Test
    void clientIpUsesRealIpHeader() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Real-IP", "172.16.0.9");
        assertEquals("172.16.0.9", IpUtils.clientIp(request));
    }
}
