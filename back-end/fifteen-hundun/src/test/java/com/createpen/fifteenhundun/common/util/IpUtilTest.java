package com.createpen.fifteenhundun.common.util;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 客户端 IP 解析：可信代理边界
 */
class IpUtilTest {

    private static MockHttpServletRequest request(String remoteAddr) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr(remoteAddr);
        return req;
    }

    @Test
    void directConnectionIgnoresAllForwardingHeaders() {
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1,::1");
        MockHttpServletRequest req = request("203.0.113.7");
        req.addHeader("CF-Connecting-IP", "198.51.100.9");
        req.addHeader("X-Forwarded-For", "198.51.100.9");

        assertEquals("203.0.113.7", ipUtil.getClientIp(req));
    }

    @Test
    void trustedLoopbackProxyPrefersCloudflareHeader() {
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1,::1");
        MockHttpServletRequest req = request("127.0.0.1");
        req.addHeader("CF-Connecting-IP", "198.51.100.9");
        req.addHeader("X-Forwarded-For", "10.0.0.2, 198.51.100.9");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void spoofedForwardedForIsIgnoredWhenCloudflareHeaderPresent() {
        // 客户端自带 X-Forwarded-For 试图伪造来源，Cloudflare 会在末尾追加真实 IP，并写入 CF-Connecting-IP
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1");
        MockHttpServletRequest req = request("127.0.0.1");
        req.addHeader("CF-Connecting-IP", "198.51.100.9");
        req.addHeader("X-Forwarded-For", "1.2.3.4, 198.51.100.9");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void withoutCloudflareHeaderWalksForwardedForRightToLeft() {
        // 最右侧是客户端伪造的值，往左第二跳才是可信代理看到的真实地址
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1,10.0.0.0/8");
        MockHttpServletRequest req = request("127.0.0.1");
        req.addHeader("X-Forwarded-For", "1.1.1.1, 198.51.100.9, 10.0.0.2");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void dockerGatewayCidrIsTrusted() {
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1,::1,172.16.0.0/12");
        MockHttpServletRequest req = request("172.18.0.5");
        req.addHeader("CF-Connecting-IP", "198.51.100.9");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void addressesOutsideTrustedCidrAreNotTrusted() {
        IpUtil ipUtil = new IpUtil(false, "172.16.0.0/12");
        MockHttpServletRequest req = request("172.32.0.5");
        req.addHeader("CF-Connecting-IP", "198.51.100.9");

        assertEquals("172.32.0.5", ipUtil.getClientIp(req));
    }

    @Test
    void expandedIpv6LoopbackMatchesShortForm() {
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1,::1");
        MockHttpServletRequest req = request("0:0:0:0:0:0:0:1");
        req.addHeader("X-Real-IP", "198.51.100.9");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void garbageInClientSuppliedPartIsIgnored() {
        // 最右侧一跳合法且非可信代理，它就是客户端；更左侧的垃圾是客户端自带的，不影响判断
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1");
        MockHttpServletRequest req = request("127.0.0.1");
        req.addHeader("X-Forwarded-For", "unknown, 198.51.100.9");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void garbageInTrustedHopFallsBackToProxyAddress() {
        // 需要采信的那一跳不是合法 IP：整条链不可信，宁可退回代理地址也不猜
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1,10.0.0.0/8");
        MockHttpServletRequest req = request("127.0.0.1");
        req.addHeader("X-Forwarded-For", "198.51.100.9, not-an-ip, 10.0.0.2");

        assertEquals("127.0.0.1", ipUtil.getClientIp(req));
    }

    @Test
    void missingRemoteAddressIsUnknown() {
        IpUtil ipUtil = new IpUtil(false, "127.0.0.1");
        assertEquals("unknown", ipUtil.getClientIp(request(null)));
    }

    @Test
    void legacySwitchStillHonoursForwardedFor() {
        IpUtil ipUtil = new IpUtil(true, "");
        MockHttpServletRequest req = request("203.0.113.7");
        req.addHeader("X-Forwarded-For", "198.51.100.9, 10.0.0.1");

        assertEquals("198.51.100.9", ipUtil.getClientIp(req));
    }

    @Test
    void invalidTrustedProxyConfigFailsFast() {
        try {
            new IpUtil(false, "not-an-ip");
            org.junit.jupiter.api.Assertions.fail("非法配置应当抛出 IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // 部署配置错误应在启动时暴露，而不是运行时静默失效
        }
    }
}
