package com.createpen.fifteenhundun.common.util;

import com.createpen.fifteenhundun.common.config.TurnstileProperties;
import com.createpen.fifteenhundun.common.exception.MyException.CaptchaException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/**
 * Cloudflare Turnstile 服务端校验
 * <p>
 * 前端令牌必须由后端拿到 Cloudflare 的 siteverify 接口核对，前端自己渲染成功不算数。
 * 这里采取"失败即拒绝"：令牌缺失、校验不通过、请求超时、响应无法解析，一律抛 CaptchaException。
 */
@Slf4j
@Component
public class TurnstileVerifier {

    /** Turnstile 令牌长度远小于此值；超长输入直接拒绝，不浪费一次外部请求 */
    static final int MAX_TOKEN_LENGTH = 2048;

    private final TurnstileProperties properties;
    private final ObjectMapper objectMapper;
    private final RestClient restClient;

    // 有两个构造方法，必须显式告诉 Spring 用哪一个，否则启动时报 "No default constructor found"
    @Autowired
    public TurnstileVerifier(TurnstileProperties properties, ObjectMapper objectMapper) {
        this(properties, objectMapper, RestClient.builder()
                .requestFactory(timeoutFactory(properties.getTimeoutMillis()))
                .build());
    }

    /** 供测试注入自定义 RestClient（例如绑定 MockRestServiceServer） */
    TurnstileVerifier(TurnstileProperties properties, ObjectMapper objectMapper, RestClient restClient) {
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.restClient = restClient;
    }

    private static SimpleClientHttpRequestFactory timeoutFactory(long timeoutMillis) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        int timeout = (int) Math.min(Integer.MAX_VALUE, timeoutMillis);
        factory.setConnectTimeout(timeout);
        factory.setReadTimeout(timeout);
        return factory;
    }

    public boolean isEnabled() {
        return properties.isEnabled();
    }

    /**
     * 校验前端提交的 Turnstile 令牌，失败抛出 CaptchaException。未开启人机验证时直接放行。
     *
     * @param token    前端组件生成的令牌（一次性，约 5 分钟有效）
     * @param remoteIp 客户端 IP，传给 Cloudflare 作为辅助判断，可为 null
     */
    public void verify(String token, String remoteIp) {
        if (!properties.isEnabled()) {
            return;
        }
        if (token == null || token.isBlank()) {
            throw new CaptchaException("请先完成人机验证");
        }
        token = token.trim();
        if (token.length() > MAX_TOKEN_LENGTH) {
            throw new CaptchaException("人机验证未通过，请重试");
        }

        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("secret", properties.getSecretKey());
        form.add("response", token);
        if (remoteIp != null && !remoteIp.isBlank() && !"unknown".equals(remoteIp)) {
            form.add("remoteip", remoteIp);
        }

        String body;
        try {
            body = restClient.post()
                    .uri(properties.getVerifyUrl())
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(form)
                    .retrieve()
                    .body(String.class);
        } catch (RestClientResponseException e) {
            log.error("Turnstile 校验接口返回错误状态 {}，拒绝本次请求", e.getStatusCode().value());
            throw new CaptchaException("人机验证服务暂时不可用，请稍后重试");
        } catch (ResourceAccessException e) {
            log.error("Turnstile 校验接口无法访问，拒绝本次请求: {}", e.getMessage());
            throw new CaptchaException("人机验证服务暂时不可用，请稍后重试");
        }

        boolean success = false;
        try {
            JsonNode node = objectMapper.readTree(body);
            success = node != null && node.path("success").asBoolean(false);
            if (!success) {
                log.warn("Turnstile 校验未通过，error-codes={}", node == null ? null : node.path("error-codes").toString());
            }
        } catch (Exception e) {
            log.error("Turnstile 校验响应无法解析，拒绝本次请求", e);
        }
        if (!success) {
            throw new CaptchaException("人机验证未通过，请重试");
        }
    }
}
