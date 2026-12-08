package com.createpen.fifteenhundun.module.share.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 分享链接地址校验：服务器会代用户抓取链接，必须挡住内网地址
 */
class SafeUrlTest {

    @Test
    void normalHttpUrlsAreAccepted() {
        assertEquals("https://example.com/a?b=1#c", SafeUrl.normalize("  https://example.com/a?b=1#c "));
        assertEquals("http://example.com", SafeUrl.normalize("http://example.com"));
    }

    @Test
    void nonHttpSchemesAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("ftp://example.com/a"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("javascript:alert(1)"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("file:///etc/passwd"));
    }

    @Test
    void malformedUrlsAreRejected() {
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize(""));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("not a url"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("https://"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("https://user:pass@example.com"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.normalize("https://exa mple.com"));
    }

    @Test
    void privateAndLoopbackHostsAreRejected() throws Exception {
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("localhost"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("a.local"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("127.0.0.1"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("10.0.0.5"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("172.16.0.1"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("192.168.1.1"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("169.254.169.254"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("100.100.100.200"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("0.0.0.0"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("[::1]"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("::1"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("fe80::1"));
        assertThrows(IllegalArgumentException.class, () -> SafeUrl.requirePublicHost("fd00::1"));
    }

    @Test
    void publicAddressesPass() throws Exception {
        assertDoesNotThrow(() -> SafeUrl.requirePublicHost("8.8.8.8"));
        assertDoesNotThrow(() -> SafeUrl.requirePublicHost("1.1.1.1"));
        assertDoesNotThrow(() -> SafeUrl.requirePublicHost("2606:4700:4700::1111"));
    }

    @Test
    void unresolvableHostIsReportedAsFailure() {
        assertThrows(java.net.UnknownHostException.class, () -> SafeUrl.requirePublicHost("does-not-exist.invalid"));
    }
}
