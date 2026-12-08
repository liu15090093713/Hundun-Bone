package com.createpen.fifteenhundun.common.util;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 令牌的生成与解析必须真的跑一遍：旧版 jjwt 依赖 javax.xml.bind.DatatypeConverter，
 * 缺少 JAXB 时只有运行到这里才会暴露（曾导致线上登录全部 500）。
 */
class JwtUtilTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-0123456789";

    @Test
    void tokenRoundTrip() {
        JwtUtil jwtUtil = new JwtUtil(SECRET, 60_000L);
        String token = jwtUtil.makeToken(7, "alice");

        Claims claims = jwtUtil.solveToken(token);
        assertEquals(7, claims.get("id", Integer.class));
        assertEquals("alice", claims.get("username", String.class));
    }

    @Test
    void weakOrMissingSecretIsRejected() {
        assertThrows(IllegalStateException.class, () -> new JwtUtil("", 60_000L));
        assertThrows(IllegalStateException.class, () -> new JwtUtil("too-short", 60_000L));
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtUtil jwtUtil = new JwtUtil(SECRET, 60_000L);
        String token = jwtUtil.makeToken(7, "alice");
        assertThrows(RuntimeException.class, () -> jwtUtil.solveToken(token.substring(0, token.length() - 2) + "xx"));
    }
}
