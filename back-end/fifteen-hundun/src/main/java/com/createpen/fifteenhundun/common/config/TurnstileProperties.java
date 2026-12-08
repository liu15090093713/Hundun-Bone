package com.createpen.fifteenhundun.common.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Cloudflare Turnstile（注册防机器人）配置
 * 密钥只从环境变量 TURNSTILE_SITE_KEY / TURNSTILE_SECRET_KEY 读取，禁止写死在源码中
 */
@Component
public class TurnstileProperties {

    private final boolean enabled;
    private final String siteKey;
    private final String secretKey;
    private final String verifyUrl;
    private final long timeoutMillis;

    public TurnstileProperties(@Value("${app.turnstile.enabled:false}") boolean enabled,
                               @Value("${app.turnstile.site-key:}") String siteKey,
                               @Value("${app.turnstile.secret-key:}") String secretKey,
                               @Value("${app.turnstile.verify-url:https://challenges.cloudflare.com/turnstile/v0/siteverify}") String verifyUrl,
                               @Value("${app.turnstile.timeout-millis:5000}") long timeoutMillis) {
        // 开启但没配密钥属于部署错误：宁可启动失败，也不能带着"以为有防护、实际没有"的状态上线
        if (enabled && (isBlank(secretKey) || isBlank(siteKey))) {
            throw new IllegalStateException("Turnstile 已开启但密钥缺失，请设置环境变量 TURNSTILE_SITE_KEY 与 TURNSTILE_SECRET_KEY");
        }
        if (isBlank(verifyUrl)) {
            throw new IllegalStateException("Turnstile 校验地址为空，请检查 TURNSTILE_VERIFY_URL");
        }
        if (timeoutMillis <= 0) {
            throw new IllegalStateException("Turnstile 超时时间必须大于 0，请检查 TURNSTILE_TIMEOUT_MILLIS");
        }
        this.enabled = enabled;
        this.siteKey = siteKey == null ? "" : siteKey.trim();
        this.secretKey = secretKey == null ? "" : secretKey.trim();
        this.verifyUrl = verifyUrl.trim();
        this.timeoutMillis = timeoutMillis;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getSiteKey() {
        return siteKey;
    }

    /** 仅用于服务端校验，绝不能出现在任何响应里 */
    public String getSecretKey() {
        return secretKey;
    }

    public String getVerifyUrl() {
        return verifyUrl;
    }

    public long getTimeoutMillis() {
        return timeoutMillis;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
