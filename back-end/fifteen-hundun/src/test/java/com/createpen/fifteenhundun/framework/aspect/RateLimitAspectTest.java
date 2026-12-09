package com.createpen.fifteenhundun.framework.aspect;

import com.createpen.fifteenhundun.common.anno.RateLimit;
import com.createpen.fifteenhundun.common.exception.MyException.RateLimitException;
import com.createpen.fifteenhundun.module.auth.controller.LoginController;
import com.createpen.fifteenhundun.module.auth.pojo.dto.LoginUsernamePasswordRequestDTO;
import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.data.redis.connection.RedisStandaloneConfiguration;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.lang.reflect.Method;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 限流切面测试（依赖本机 redis: localhost:6379）
 */
class RateLimitAspectTest {

    private LettuceConnectionFactory factory;
    private StringRedisTemplate template;
    private RateLimitAspect aspect;

    @BeforeEach
    void setUp() {
        factory = new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 6379));
        factory.afterPropertiesSet();
        template = new StringRedisTemplate(factory);
        template.afterPropertiesSet();
        aspect = new RateLimitAspect(template, new com.createpen.fifteenhundun.common.util.IpUtil(false));
        cleanKeys();
    }

    @AfterEach
    void tearDown() {
        cleanKeys();
        RequestContextHolder.resetRequestAttributes();
        factory.destroy();
    }

    private void cleanKeys() {
        Set<String> keys = template.keys("ratelimit:*");
        if (keys != null && !keys.isEmpty()) {
            template.delete(keys);
        }
    }

    //模拟一次带请求上下文的调用
    private Object call(String ip, String forwardedFor, Method method, Object... args) throws Throwable {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr(ip);
        if (forwardedFor != null) {
            request.addHeader("X-Forwarded-For", forwardedFor);
        }
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
            when(pjp.getArgs()).thenReturn(args);
            when(pjp.proceed()).thenReturn("OK");
            RateLimit rateLimit = method.getAnnotation(RateLimit.class);
            assertNotNull(rateLimit, "被测方法必须带 @RateLimit");
            return aspect.aroundMethod(pjp, rateLimit);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void loginEndpointBlocksWhenIpExceedsLimit() throws Throwable {
        Method method = LoginController.class.getMethod("loginUsernamePassword", LoginUsernamePasswordRequestDTO.class);
        LoginUsernamePasswordRequestDTO dto = new LoginUsernamePasswordRequestDTO();
        dto.setUsername("attacker");
        dto.setPassword("Sup3rSecret!");

        //注解配置 10 次/60 秒
        for (int i = 0; i < 10; i++) {
            assertEquals("OK", call("1.2.3.4", null, method, dto));
        }
        assertThrows(RateLimitException.class, () -> call("1.2.3.4", null, method, dto));

        //resetOnSuccess: 成功调用后账号维度计数应被清空 IP 维度保留
        assertFalse(template.hasKey("ratelimit:login:username-password:id:attacker"));
        assertTrue(template.hasKey("ratelimit:login:username-password:ip:1.2.3.4"));
    }

    void windowExpiresAndAllowsRequestsAgain() throws Throwable {
        Method method = ShortWindowTarget.class.getMethod("hit", String.class);

        assertEquals("OK", call("3.3.3.3", null, method, "u1"));
        assertEquals("OK", call("3.3.3.3", null, method, "u1"));
        assertThrows(RateLimitException.class, () -> call("3.3.3.3", null, method, "u1"));

        //窗口 2 秒 过期后恢复
        try {
            Thread.sleep(2100);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            fail(e);
        }
        assertEquals("OK", call("3.3.3.3", null, method, "u1"));
    }

    @Test
    void passwordNeverStoredInRedisKey() throws Throwable {
        Method method = LoginController.class.getMethod("loginUsernamePassword", LoginUsernamePasswordRequestDTO.class);
        LoginUsernamePasswordRequestDTO dto = new LoginUsernamePasswordRequestDTO();
        dto.setUsername("victim");
        dto.setPassword("Sup3rSecret!Passw0rd");

        call("4.4.4.4", null, method, dto);

        Set<String> keys = template.keys("ratelimit:*");
        assertNotNull(keys);
        assertFalse(keys.isEmpty());
        for (String key : keys) {
            assertFalse(key.contains("Sup3rSecret"), "redis key 中不得出现密码: " + key);
        }
    }

    // 默认的可信代理是 127.0.0.1 / ::1；只有请求直接来自这些地址时才读取转发头
    private static final String LOGIN_IP_KEY = "ratelimit:login:username-password:ip:";

    private static Method loginMethod() throws Throwable {
        return LoginController.class.getMethod("loginUsernamePassword", LoginUsernamePasswordRequestDTO.class);
    }

    private static LoginUsernamePasswordRequestDTO credentials(String username) {
        LoginUsernamePasswordRequestDTO dto = new LoginUsernamePasswordRequestDTO();
        dto.setUsername(username);
        dto.setPassword("password1");
        return dto;
    }

    @Test
    void ignoresForwardedForHeaderWhenRequestDoesNotComeFromTrustedProxy() throws Throwable {
        // 8.8.8.8 不是可信代理：X-Forwarded-For 可能是客户端自己伪造的，必须忽略
        call("8.8.8.8", "9.9.9.9", loginMethod(), credentials("u1"));

        assertTrue(template.hasKey(LOGIN_IP_KEY + "8.8.8.8"), "应按直连地址限流");
        assertFalse(template.hasKey(LOGIN_IP_KEY + "9.9.9.9"), "不应采信来路不明的 X-Forwarded-For");
    }

    @Test
    void usesRealClientIpBehindTrustedProxy() throws Throwable {
        // 请求来自本机反代（127.0.0.1），反代在 X-Forwarded-For 末尾追加了自己这一跳
        call("127.0.0.1", "9.9.9.9, 127.0.0.1", loginMethod(), credentials("u2"));

        assertTrue(template.hasKey(LOGIN_IP_KEY + "9.9.9.9"), "应取到真实客户端 IP");
    }

    @Test
    void clientSuppliedPrefixInForwardedForIsIgnored() throws Throwable {
        // 最左边的 1.2.3.4 是客户端自己写进去的，真实客户端是 9.9.9.9
        call("127.0.0.1", "1.2.3.4, 9.9.9.9", loginMethod(), credentials("u3"));

        assertTrue(template.hasKey(LOGIN_IP_KEY + "9.9.9.9"), "应取最右侧第一个非可信代理的地址");
        assertFalse(template.hasKey(LOGIN_IP_KEY + "1.2.3.4"), "不应采信客户端伪造的前缀");
    }

    @Test
    void aopProxyEnforcesLimitThroughSpringContext() {
        try (AnnotationConfigApplicationContext ctx = new AnnotationConfigApplicationContext(AspectTestConfig.class)) {
            ProxiedTarget proxied = ctx.getBean(ProxiedTarget.class);

            assertEquals("OK", proxied.hit("userA"));
            assertEquals("OK", proxied.hit("userA"));
            //第 3 次超过 2 次/60 秒 说明切点绑定与代理均生效
            RateLimitException e = assertThrows(RateLimitException.class, () -> proxied.hit("userA"));
            assertNotNull(e.getMessage());
        }
    }

    //供窗口过期测试使用的短窗口目标
    static class ShortWindowTarget {
        @RateLimit(count = 2, time = 2, key = "test:short-window")
        public String hit(String user) {
            return "OK";
        }
    }

    //供 AOP 上下文测试使用的代理目标
    static class ProxiedTarget {
        @RateLimit(count = 2, time = 60, key = "test:proxied")
        public String hit(String user) {
            return "OK";
        }
    }

    @Configuration
    @EnableAspectJAutoProxy
    static class AspectTestConfig {
        @Bean
        LettuceConnectionFactory redisConnectionFactory() {
            return new LettuceConnectionFactory(new RedisStandaloneConfiguration("localhost", 6379));
        }

        @Bean
        StringRedisTemplate stringRedisTemplate(LettuceConnectionFactory connectionFactory) {
            return new StringRedisTemplate(connectionFactory);
        }

        @Bean
        RateLimitAspect rateLimitAspect(StringRedisTemplate stringRedisTemplate) {
            return new RateLimitAspect(stringRedisTemplate, new com.createpen.fifteenhundun.common.util.IpUtil(false));
        }

        @Bean
        ProxiedTarget proxiedTarget() {
            return new ProxiedTarget();
        }
    }
}
