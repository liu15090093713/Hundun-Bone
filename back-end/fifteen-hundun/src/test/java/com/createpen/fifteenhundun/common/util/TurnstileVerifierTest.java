package com.createpen.fifteenhundun.common.util;

import com.createpen.fifteenhundun.common.config.TurnstileProperties;
import com.createpen.fifteenhundun.common.exception.MyException.CaptchaException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

/**
 * Turnstile 服务端校验：只认 Cloudflare 的 siteverify 结果，任何异常都拒绝。
 * 未设置预期的请求一旦发出，MockRestServiceServer 会直接让用例失败，
 * 因此"不应发起外部请求"的用例不需要额外的断言。
 */
class TurnstileVerifierTest {

    private static final String VERIFY_URL = "https://challenges.cloudflare.com/turnstile/v0/siteverify";
    private static final String SECRET = "unit-test-secret";

    private final ObjectMapper objectMapper = new ObjectMapper();
    private MockRestServiceServer server;

    private TurnstileVerifier verifier(boolean enabled) {
        RestClient.Builder builder = RestClient.builder();
        // bindTo 会把 mock 请求工厂装进 builder；之后再 build 才不会绕过 mock 打到真实接口
        server = MockRestServiceServer.bindTo(builder).build();
        TurnstileProperties properties = new TurnstileProperties(
                enabled, "site-key", SECRET, VERIFY_URL, 2000);
        return new TurnstileVerifier(properties, objectMapper, builder.build());
    }

    @Test
    void validTokenPassesAndSendsSecretTokenAndClientIp() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL))
                .andExpect(method(HttpMethod.POST))
                .andExpect(request -> {
                    String form = ((MockClientHttpRequest) request).getBodyAsString();
                    assertTrue(form.contains("secret=" + SECRET), "必须携带 secret");
                    assertTrue(form.contains("response=valid-token"), "必须携带前端令牌");
                    assertTrue(form.contains("remoteip=198.51.100.9"), "必须携带客户端 IP");
                })
                .andRespond(withSuccess("{\"success\":true,\"hostname\":\"example.com\"}", MediaType.APPLICATION_JSON));

        assertDoesNotThrow(() -> verifier.verify("valid-token", "198.51.100.9"));
        server.verify();
    }

    @Test
    void cloudflareFailureRejectsRegistration() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL))
                .andRespond(withSuccess("{\"success\":false,\"error-codes\":[\"invalid-input-response\"]}",
                        MediaType.APPLICATION_JSON));

        assertThrows(CaptchaException.class, () -> verifier.verify("bad-token", "198.51.100.9"));
    }

    @Test
    void reusedOrExpiredTokenRejectsRegistration() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL))
                .andRespond(withSuccess("{\"success\":false,\"error-codes\":[\"timeout-or-duplicate\"]}",
                        MediaType.APPLICATION_JSON));

        assertThrows(CaptchaException.class, () -> verifier.verify("used-token", "198.51.100.9"));
    }

    @Test
    void blankTokenIsRejectedWithoutCallingCloudflare() {
        TurnstileVerifier verifier = verifier(true);

        assertThrows(CaptchaException.class, () -> verifier.verify("  ", "198.51.100.9"));
        server.verify();
    }

    @Test
    void networkErrorFailsClosed() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL))
                .andRespond(withException(new java.io.IOException("connection timed out")));

        assertThrows(CaptchaException.class, () -> verifier.verify("valid-token", "198.51.100.9"));
    }

    @Test
    void serverErrorFailsClosed() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL)).andRespond(withServerError());

        assertThrows(CaptchaException.class, () -> verifier.verify("valid-token", "198.51.100.9"));
    }

    @Test
    void unparsableBodyFailsClosed() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL)).andRespond(withSuccess("<html>oops</html>", MediaType.TEXT_HTML));

        assertThrows(CaptchaException.class, () -> verifier.verify("valid-token", "198.51.100.9"));
    }

    @Test
    void missingSuccessFlagFailsClosed() {
        TurnstileVerifier verifier = verifier(true);
        server.expect(requestTo(VERIFY_URL)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        assertThrows(CaptchaException.class, () -> verifier.verify("valid-token", "198.51.100.9"));
    }

    @Test
    void oversizedTokenIsRejectedWithoutCallingCloudflare() {
        TurnstileVerifier verifier = verifier(true);
        String huge = "x".repeat(TurnstileVerifier.MAX_TOKEN_LENGTH + 1);

        assertThrows(CaptchaException.class, () -> verifier.verify(huge, "198.51.100.9"));
        server.verify();
    }

    @Test
    void disabledVerifierSkipsVerificationEntirely() {
        TurnstileVerifier verifier = verifier(false);

        assertDoesNotThrow(() -> verifier.verify(null, null));
        server.verify();
    }

    @Test
    void enablingWithoutSecretFailsAtConstruction() {
        assertThrows(IllegalStateException.class,
                () -> new TurnstileProperties(true, "", "", VERIFY_URL, 2000));
    }
}
