package com.createpen.fifteenhundun.module.auth.service;

import com.createpen.fifteenhundun.common.config.TurnstileProperties;
import com.createpen.fifteenhundun.common.exception.MyException.CaptchaException;
import com.createpen.fifteenhundun.common.util.IpUtil;
import com.createpen.fifteenhundun.common.util.TurnstileVerifier;
import com.createpen.fifteenhundun.module.auth.pojo.dto.RegisterDTO;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 注册防刷闸门：蜜罐命中即静默丢弃；未命中才进入人机验证
 */
class RegisterGuardTest {

    private final TurnstileVerifier verifier = mock(TurnstileVerifier.class);
    private final TurnstileProperties properties = mock(TurnstileProperties.class);
    private final IpUtil ipUtil = new IpUtil(false, "127.0.0.1");
    private final RegisterGuard guard = new RegisterGuard(verifier, properties, ipUtil);

    private static RegisterDTO dto(String honeypot, String token) {
        RegisterDTO dto = new RegisterDTO();
        dto.setUsername("alice");
        dto.setPassword("secret123");
        dto.setWebsiteUrl(honeypot);
        dto.setTurnstileToken(token);
        return dto;
    }

    private static MockHttpServletRequest requestFrom(String ip) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr(ip);
        return req;
    }

    @Test
    void filledHoneypotIsBot() {
        assertTrue(guard.isBot(dto("http://spam.example", "token"), requestFrom("203.0.113.7")));
        assertFalse(guard.isBot(dto("   ", "token"), requestFrom("203.0.113.7")), "纯空白不算填写");
    }

    @Test
    void emptyHoneypotIsNotBot() {
        assertFalse(guard.isBot(dto(null, "token"), requestFrom("203.0.113.7")));
        assertFalse(guard.isBot(dto("", "token"), requestFrom("203.0.113.7")));
    }

    @Test
    void captchaDisabledSkipsVerification() {
        when(properties.isEnabled()).thenReturn(false);
        when(verifier.isEnabled()).thenReturn(false);

        guard.verifyCaptcha(dto(null, null), requestFrom("203.0.113.7"));

        verify(verifier, never()).verify(any(), any());
        assertFalse(guard.isCaptchaEnabled());
    }

    @Test
    void captchaEnabledVerifiesTokenWithRealClientIp() {
        when(properties.isEnabled()).thenReturn(true);
        when(verifier.isEnabled()).thenReturn(true);

        guard.verifyCaptcha(dto(null, "token-123"), requestFrom("203.0.113.7"));

        verify(verifier).verify("token-123", "203.0.113.7");
        assertTrue(guard.isCaptchaEnabled());
    }

    @Test
    void verifierFailurePropagatesAsCaptchaException() {
        when(verifier.isEnabled()).thenReturn(true);
        doThrow(new CaptchaException("人机验证未通过，请重试"))
                .when(verifier).verify(anyString(), anyString());

        assertThrows(CaptchaException.class,
                () -> guard.verifyCaptcha(dto(null, "bad"), requestFrom("203.0.113.7")));
    }

    @Test
    void captchaCheckIsSafeWithoutRequest() {
        when(verifier.isEnabled()).thenReturn(true);
        assertDoesNotThrow(() -> guard.verifyCaptcha(dto(null, "token"), null));
        verify(verifier).verify("token", null);
    }

    @Test
    void nullDtoNeverTriggersVerification() {
        assertDoesNotThrow(() -> guard.verifyCaptcha(null, requestFrom("203.0.113.7")));
        assertFalse(guard.isBot(null, requestFrom("203.0.113.7")));
    }
}
