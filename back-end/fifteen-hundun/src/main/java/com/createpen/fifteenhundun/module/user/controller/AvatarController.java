package com.createpen.fifteenhundun.module.user.controller;

import com.createpen.fifteenhundun.common.anno.RateLimit;
import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.user.pojo.Entity.UserAvatar;
import com.createpen.fifteenhundun.module.user.service.AvatarService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * 头像接口。上传与恢复默认需要登录；读取图片不需要——网页显示图片时带不上登录凭证，
 * 所以图片地址里带一个随机片段，只有知道地址的人才能看到。
 */
@Slf4j
@RestController
public class AvatarController {

    private final AvatarService avatarService;

    public AvatarController(AvatarService avatarService) {
        this.avatarService = avatarService;
    }

    /** 上传或替换自己的头像，返回可以直接放进 img 的地址 */
    @RateLimit(count = 20, time = 3600, key = "user:avatar")
    @PostMapping("/user/avatar")
    public Result<Map<String, String>> upload(@RequestParam("file") MultipartFile file) {
        String url = avatarService.upload(file);
        return Result.success(Map.of("avatarUrl", url));
    }

    /** 恢复默认头像 */
    @DeleteMapping("/user/avatar")
    public Result<Void> reset() {
        avatarService.reset();
        return Result.success();
    }

    /**
     * 取头像图片。地址里的片段每次上传都会变，所以可以长期缓存：
     * 换头像后地址也换了，浏览器不会拿旧图。
     */
    @GetMapping("/avatar/{token}")
    public ResponseEntity<byte[]> image(@PathVariable String token) {
        UserAvatar avatar = avatarService.findByToken(token);
        if (avatar == null || avatar.getData() == null) {
            return ResponseEntity.notFound().build();
        }
        MediaType type = MediaType.parseMediaType(avatar.getContentType());
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
                .body(avatar.getData());
    }
}
