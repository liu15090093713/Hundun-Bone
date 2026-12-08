package com.createpen.fifteenhundun.common.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.SmartLifecycle;
import org.springframework.context.annotation.Configuration;
import redis.embedded.RedisServer;

/**
 * 本地开发用的嵌入式 Redis：设置 REDIS_EMBEDDED=true 时，应用启动时自己拉起一个 Redis 进程，
 * 关闭时一并退出。仅用于开发环境，生产环境请使用独立的 Redis。
 * <p>
 * 如果端口已被占用（例如本机已经装了 Redis），这里不报错，应用改为连接那个已存在的 Redis。
 */
@Slf4j
@Configuration
@ConditionalOnProperty(name = "app.redis.embedded", havingValue = "true")
public class EmbeddedRedisConfig implements SmartLifecycle {

    private final int port;
    private RedisServer server;
    private volatile boolean running;

    public EmbeddedRedisConfig(@Value("${spring.data.redis.port:6379}") int port) {
        this.port = port;
    }

    @Override
    public void start() {
        try {
            server = RedisServer.newRedisServer().port(port).build();
            server.start();
            running = true;
            log.info("已启动本地开发用的嵌入式 Redis，端口 {}", port);
        } catch (Exception e) {
            // 端口被占用最常见：本机已有 Redis 在运行，直接用它
            server = null;
            log.warn("嵌入式 Redis 未能启动（{}），将连接 {} 端口上已有的 Redis", e.getMessage(), port);
        }
    }

    @Override
    public void stop() {
        if (server != null) {
            try {
                server.stop();
            } catch (Exception e) {
                log.debug("关闭嵌入式 Redis 时出错：{}", e.getMessage());
            }
        }
        running = false;
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    @Override
    public int getPhase() {
        // 尽早启动：Redis 配置类在连接时才会用到它
        return Integer.MIN_VALUE;
    }
}
