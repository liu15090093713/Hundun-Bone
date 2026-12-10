package com.createpen.fifteenhundun.common.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.CacheControl;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.method.HandlerTypePredicate;
import org.springframework.web.servlet.config.annotation.PathMatchConfigurer;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/**
 * 网页与接口的分工：
 * <ul>
 *   <li>所有接口统一放在 /api 下面（由 {@link WebConfig#API_PREFIX} 加前缀），登录校验只针对这些路径。</li>
 *   <li>其余路径是网页：从网页目录提供打包后的前端文件，前端路由由 {@link SpaController} 回到 index.html。</li>
 * </ul>
 * 这样一个后端程序就能独立运行：本机打开 <a href="http://127.0.0.1:5757">http://127.0.0.1:5757</a> 即可使用，
 * 不带 /api 前缀的请求不可能到达任何接口。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    /** 所有接口的统一前缀 */
    public static final String API_PREFIX = "/api";
    /** 网页目录的配置项；默认是运行目录下的 web 文件夹 */
    public static final String WEB_ROOT_PROPERTY = "fifteen-hundun.web.root";
    static final String DEFAULT_WEB_ROOT = "./web";

    private final Environment environment;

    public WebConfig(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void configurePathMatch(PathMatchConfigurer configurer) {
        configurer.addPathPrefix(API_PREFIX, HandlerTypePredicate.forAnnotation(RestController.class));
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        Path root = webRoot();
        // 没有打包好的网页时（例如只用 Vite 开发服务器做开发），不注册，避免无效映射
        if (!servesWeb(root)) {
            return;
        }
        String location = root.toUri().toString();
        // 带哈希的构建产物，内容变了文件名就会变，可以长期缓存
        registry.addResourceHandler("/assets/**")
                .addResourceLocations(location + "assets/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
        // 其余文件（主要是 index.html）每次都要向服务器确认有没有更新
        registry.addResourceHandler("/**")
                .addResourceLocations(location)
                .setCacheControl(CacheControl.noCache());
    }

    /** 网页目录；配置的是相对路径时，相对于程序的运行目录 */
    Path webRoot() {
        return Path.of(environment.getProperty(WEB_ROOT_PROPERTY, DEFAULT_WEB_ROOT)).toAbsolutePath().normalize();
    }

    /** 目录里至少要有 index.html，才算有可以提供的网页 */
    static boolean servesWeb(Path root) {
        return root != null && Files.isRegularFile(root.resolve("index.html"));
    }
}
