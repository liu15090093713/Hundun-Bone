package com.createpen.fifteenhundun.module.auth.service;

import com.createpen.fifteenhundun.common.config.TurnstileProperties;
import com.createpen.fifteenhundun.common.util.IpUtil;
import com.createpen.fifteenhundun.common.util.TurnstileVerifier;
import com.createpen.fifteenhundun.module.auth.pojo.dto.RegisterDTO;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 注册防刷闸门：蜜罐字段 + Cloudflare Turnstile
 * <p>
 * 调用顺序由 {@link #isBot} 与 {@link #verifyCaptcha} 分开表达：
 * 先判蜜罐（零成本，命中即不动用外部校验），再做人机验证。
 */
@Slf4j
@Component
public class RegisterGuard {

    private final TurnstileVerifier turnstileVerifier;
    private final TurnstileProperties turnstileProperties;
    private final IpUtil ipUtil;

    public RegisterGuard(TurnstileVerifier turnstileVerifier,
                         TurnstileProperties turnstileProperties,
                         IpUtil ipUtil) {
        this.turnstileVerifier = turnstileVerifier;
        this.turnstileProperties = turnstileProperties;
        this.ipUtil = ipUtil;
    }

    /**
     * 蜜罐字段被填写即判定为机器人。该字段对真人不可见，浏览器自动填充也不会命中
     * （字段名与常见自动填充项不重合，且关闭了 autocomplete）。
     */
    public boolean isBot(RegisterDTO dto, HttpServletRequest request) {
        if (dto == null) {
            return false;
        }
        String honeypot = dto.getWebsiteUrl();
        if (honeypot == null || honeypot.isBlank()) {
            return false;
        }
        log.warn("注册命中蜜罐字段，已静默丢弃：ip={} username={}",
                safeIp(request), dto.getUsername());
        return true;
    }

    /**
     * 人机验证：开启后由后端向 Cloudflare 核对令牌，失败抛 CaptchaException
     */
    public void verifyCaptcha(RegisterDTO dto, HttpServletRequest request) {
        if (dto == null || !turnstileVerifier.isEnabled()) {
            return;
        }
        turnstileVerifier.verify(dto.getTurnstileToken(), safeIp(request));
    }

    /** 前端是否需要渲染人机验证组件 */
    public boolean isCaptchaEnabled() {
        return turnstileProperties.isEnabled();
    }

    /** 前端渲染组件用的公开 siteKey（secretKey 不提供任何对外访问途径） */
    public String getSiteKey() {
        return turnstileProperties.getSiteKey();
    }

    private String safeIp(HttpServletRequest request) {
        try {
            return ipUtil.getClientIp(request);
        } catch (Exception e) {
            return null;
        }
    }
}
