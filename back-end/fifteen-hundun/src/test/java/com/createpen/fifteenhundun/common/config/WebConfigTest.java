package com.createpen.fifteenhundun.common.config;

import com.createpen.fifteenhundun.module.share.controller.ShareController;
import com.createpen.fifteenhundun.module.share.controller.ShareNotificationController;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockServletContext;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.servlet.config.annotation.DelegatingWebMvcConfiguration;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 路径分工：接口全部在 /api 下，前端页面路由不在；不带 /api 的请求到不了接口
 */
class WebConfigTest {

    /** 按正式运行时的规则搭一套 Spring MVC：WebConfig 生效，两个控制器登记在容器里 */
    private static AnnotationConfigApplicationContext contextWith(Object... controllers) {
        AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext();
        context.getBeanFactory().registerSingleton("webConfig", new WebConfig(new MockEnvironment()));
        // Spring MVC 登记静态文件时需要用到 ServletContext；这里不是 Web 容器，手动给一个空的
        context.registerBean(DelegatingWebMvcConfiguration.class, () -> {
            DelegatingWebMvcConfiguration mvc = new DelegatingWebMvcConfiguration();
            mvc.setServletContext(new MockServletContext());
            return mvc;
        });
        for (Object controller : controllers) {
            context.getBeanFactory().registerSingleton(controller.getClass().getName(), controller);
        }
        context.refresh();
        return context;
    }

    /** 返回处理这个请求的控制器类型；没有控制器处理时返回 null */
    private static Class<?> handlerFor(RequestMappingHandlerMapping mapping, String method, String path) throws Exception {
        var chain = mapping.getHandler(new MockHttpServletRequest(method, path));
        return chain == null ? null : ((HandlerMethod) chain.getHandler()).getBeanType();
    }

    @Test
    void restControllersLiveUnderApiAndNothingReachesThemWithoutThePrefix() {
        try (var context = contextWith(new ShareController(null, null, null), new ShareNotificationController(null))) {
            RequestMappingHandlerMapping mapping = context.getBean(RequestMappingHandlerMapping.class);

            assertEquals(ShareController.class, handlerFor(mapping, "GET", "/api/share/feed"));
            assertEquals(ShareNotificationController.class, handlerFor(mapping, "PUT", "/api/share/notifications/read-all"));
            // 不带 /api 的同类路径不是接口
            assertNull(handlerFor(mapping, "GET", "/share/feed"));
            assertNull(handlerFor(mapping, "PUT", "/share/notifications/read-all"));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void pageRoutesFallBackToTheFrontEndEntry() {
        try (var context = contextWith(new SpaController())) {
            RequestMappingHandlerMapping mapping = context.getBean(RequestMappingHandlerMapping.class);

            // 这些都是前端路由表里的页面地址
            for (String path : new String[]{"/", "/login", "/help", "/user/feed", "/user/notifications", "/user/shares/7", "/admin"}) {
                assertEquals(SpaController.class, handlerFor(mapping, "GET", path), path);
            }
            // 未知的路径不回 index.html（否则打错的地址会得到一个网页）
            assertNull(handlerFor(mapping, "GET", "/nonexistent/page"));
            // 页面只在浏览器打开时用 GET：其他方法会被拒绝，而不是回 index.html
            assertThrows(HttpRequestMethodNotSupportedException.class, () -> handlerFor(mapping, "POST", "/user/feed"));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void pageRoutesAndApiRoutesDoNotOverlap() {
        try (var context = contextWith(new SpaController(), new ShareController(null, null, null))) {
            RequestMappingHandlerMapping mapping = context.getBean(RequestMappingHandlerMapping.class);

            // /user/... 是页面；接口路径不会被当成页面
            assertEquals(SpaController.class, handlerFor(mapping, "GET", "/user/info"));
            assertNull(handlerFor(mapping, "GET", "/api/user/feed"));
        } catch (Exception e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void webRootIsResolvedAgainstTheWorkingDirectory() {
        assertEquals(Path.of("web").toAbsolutePath().normalize(), new WebConfig(new MockEnvironment()).webRoot());
        MockEnvironment env = new MockEnvironment().withProperty(WebConfig.WEB_ROOT_PROPERTY, "local/run/web");
        assertEquals(Path.of("local/run/web").toAbsolutePath().normalize(), new WebConfig(env).webRoot());
    }

    @Test
    void webIsServedOnlyWhenIndexHtmlExists() throws Exception {
        Path dir = Files.createTempDirectory("hundun-web");
        assertFalse(WebConfig.servesWeb(dir));
        Files.createFile(dir.resolve("index.html"));
        assertTrue(WebConfig.servesWeb(dir));
        assertFalse(WebConfig.servesWeb(null));
    }
}
