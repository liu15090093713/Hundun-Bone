package com.createpen.fifteenhundun.common.config;

import com.createpen.fifteenhundun.common.response.Result;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 启动完成探针：页面文件能访问并不代表程序已经可用（内置缓存要再晚几秒才就绪），
 * 启动脚本用这个接口判断什么时候可以打开浏览器。不需要登录。
 */
@RestController
public class PingController {

    private final RedisTemplate<String, Object> redisTemplate;

    public PingController(RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    /** 缓存可以正常读写时返回 200，否则返回 500 */
    @GetMapping("/ping")
    public Result<String> ping() {
        String reply = redisTemplate.execute((RedisCallback<String>) connection -> connection.ping());
        if (!"PONG".equalsIgnoreCase(reply)) {
            throw new IllegalStateException("缓存没有正常响应：" + reply);
        }
        return Result.success("ok");
    }
}
