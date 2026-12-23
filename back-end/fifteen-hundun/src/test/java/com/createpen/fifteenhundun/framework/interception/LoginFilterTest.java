package com.createpen.fifteenhundun.framework.interception;

import com.createpen.fifteenhundun.common.config.WebConfig;
import com.createpen.fifteenhundun.common.util.JwtUtil;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import com.createpen.fifteenhundun.module.user.service.UserService;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static com.createpen.fifteenhundun.common.constant.redis.RedisConstant.TOKEN_PATH;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 登录校验：只针对 /api 下的接口；网页路径不校验，也不能借道访问接口
 */
class LoginFilterTest {

    private static final String TOKEN = "token-alice";

    private final RedisTemplate<String, Object> redisTemplate = mock(RedisTemplate.class);
    @SuppressWarnings("unchecked")
    private final ValueOperations<String, Object> values = mock(ValueOperations.class);
    private final UserService userService = mock(UserService.class);
    private final JwtUtil jwtUtil = mock(JwtUtil.class);
    // 正式运行时用的是 Spring 配置好的 ObjectMapper（支持日期类型），这里手动注册日期模块
    private final LoginFilter filter = new LoginFilter(redisTemplate, userService, jwtUtil, new ObjectMapper().findAndRegisterModules());

    private final FilterChain chain = mock(FilterChain.class);

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        when(redisTemplate.opsForValue()).thenReturn(values);
    }

    private void givenLoggedInUser(int status) throws Exception {
        Claims claims = mock(Claims.class);
        when(claims.get("id", Integer.class)).thenReturn(5);
        when(claims.get("username", String.class)).thenReturn("alice");
        when(jwtUtil.solveToken(TOKEN)).thenReturn(claims);
        when(values.get(TOKEN_PATH + 5)).thenReturn(TOKEN);
        User user = new User();
        user.setId(5L);
        user.setStatus(status);
        when(userService.selectUserById(5L)).thenReturn(user);
    }

    private void send(String method, String path) throws Exception {
        request = new MockHttpServletRequest(method, path);
        response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
    }

    @Test
    void pagesAndStaticFilesDoNotRequireLogin() throws Exception {
        for (String path : new String[]{"/", "/login", "/user/feed", "/user/notifications", "/admin", "/assets/app.js", "/favicon.ico", "/index.html"}) {
            send("GET", path);
            assertEquals(200, response.getStatus(), path);
            verify(chain).doFilter(request, response);
        }
        verifyNoInteractions(jwtUtil, userService);
    }

    @Test
    void apiRequiresLoginEvenWhenPathLooksLikeAPage() throws Exception {
        send("GET", "/api/user/info");

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("未登录"));
        verifyNoInteractions(chain);
    }

    @Test
    void loginAndRegisterAreOpen() throws Exception {
        send("POST", "/api/user/login/username-password");
        send("POST", "/api/user/register");
        send("GET", "/api/user/register/captcha-config");
        // 启动脚本用它判断程序是否就绪
        send("GET", "/api/ping");

        verify(chain, times(4)).doFilter(any(), any());
    }

    @Test
    void pingOnlyAnswersToGet() throws Exception {
        send("POST", "/api/ping");

        assertEquals(401, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void logoutStillNeedsLogin() throws Exception {
        send("POST", "/api/user/login/logout");

        assertEquals(401, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void expiredTokenIsRejected() throws Exception {
        givenLoggedInUser(1);
        // Redis 里的 token 已经换了（例如在其他设备重新登录）
        when(values.get(TOKEN_PATH + 5)).thenReturn("another-token");
        request = new MockHttpServletRequest("GET", "/api/share/feed");
        request.addHeader("Authorization", "Bearer " + TOKEN);
        response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void ordinaryUserCannotCallAdminApi() throws Exception {
        givenLoggedInUser(1);
        request = new MockHttpServletRequest("GET", "/api/admin/logs");
        request.addHeader("Authorization", "Bearer " + TOKEN);
        response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void adminCanCallAdminApiAndSessionIsExtended() throws Exception {
        givenLoggedInUser(2);
        request = new MockHttpServletRequest("GET", "/api/admin/logs");
        request.addHeader("Authorization", "Bearer " + TOKEN);
        response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(200, response.getStatus());
        verify(chain).doFilter(request, response);
        verify(redisTemplate).expire(eq(TOKEN_PATH + 5), anyLong(), any());
    }

    @Test
    void bannedUserIsRejected() throws Exception {
        givenLoggedInUser(-1);
        request = new MockHttpServletRequest("GET", "/api/share/feed");
        request.addHeader("Authorization", "Bearer " + TOKEN);
        response = new MockHttpServletResponse();

        filter.doFilter(request, response, chain);

        assertEquals(403, response.getStatus());
        verifyNoInteractions(chain);
    }

    @Test
    void shareMediaIsPublicForGetOnly() throws Exception {
        send("GET", "/api/media/" + "a".repeat(32));

        assertEquals(200, response.getStatus());
        verify(chain).doFilter(request, response);
        verifyNoInteractions(jwtUtil, userService);
    }

    @Test
    void uploadingOrDeletingMediaStillNeedsLogin() throws Exception {
        send("POST", "/api/share/media");
        assertEquals(401, response.getStatus());
        send("DELETE", "/api/media/" + "a".repeat(32));
        assertEquals(401, response.getStatus());
        send("POST", "/api/media/" + "a".repeat(32));
        assertEquals(401, response.getStatus());

        verifyNoInteractions(chain);
    }

    @Test
    void isApiOnlyMatchesThePrefixedPaths() {
        assertTrue(LoginFilter.isApi("/api/share/feed"));
        assertTrue(LoginFilter.isApi("/api/admin/logs"));
        assertFalse(LoginFilter.isApi("/api"));
        assertFalse(LoginFilter.isApi("/apiary"));
        assertFalse(LoginFilter.isApi("/share/feed"));
        assertFalse(LoginFilter.isApi("/user/login/username-password"));
        assertEquals("/api", WebConfig.API_PREFIX);
    }
}
