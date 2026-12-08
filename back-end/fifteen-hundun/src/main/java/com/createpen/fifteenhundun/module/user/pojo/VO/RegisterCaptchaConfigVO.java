package com.createpen.fifteenhundun.module.user.pojo.VO;

/**
 * 注册页人机验证配置（可公开）：只暴露是否开启与前端 siteKey，绝不含 secretKey
 */
public record RegisterCaptchaConfigVO(boolean enabled, String siteKey) {
}
