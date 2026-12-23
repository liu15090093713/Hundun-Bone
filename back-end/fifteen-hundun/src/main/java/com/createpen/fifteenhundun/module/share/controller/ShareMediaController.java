package com.createpen.fifteenhundun.module.share.controller;

import com.createpen.fifteenhundun.common.anno.RateLimit;
import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareMediaVO;
import com.createpen.fifteenhundun.module.share.service.ShareMediaService;
import com.createpen.fifteenhundun.module.share.service.ShareMediaService.MediaFile;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRange;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * 分享媒体接口。上传与删除需要登录；读取图片/视频不需要——网页里的 img / video
 * 带不上登录凭证，靠地址里的随机 token 保护（与头像同理）。
 */
@Slf4j
@RestController
public class ShareMediaController {

    private final ShareMediaService mediaService;

    public ShareMediaController(ShareMediaService mediaService) {
        this.mediaService = mediaService;
    }

    /** 上传一张图片（type=1）或一个视频（type=2）。此时还没有发布，需要在发布/编辑时带上 token */
    @RateLimit(count = 200, time = 3600, key = "share:media")
    @PostMapping("/share/media")
    public Result<ShareMediaVO> upload(@RequestParam("file") MultipartFile file, @RequestParam("type") int type) {
        return Result.success(mediaService.upload(file, type));
    }

    /** 删除刚上传、还没发布的媒体；已发布的媒体需要通过编辑分享来移除 */
    @DeleteMapping("/share/media/{token}")
    public Result<Void> remove(@PathVariable String token) {
        mediaService.removeUnbound(token);
        return Result.success();
    }

    /**
     * 读取图片/视频。地址里的 token 每条媒体都不同且不会改变，可以长期缓存。
     * 视频体积较大，支持 HTTP Range 请求以便浏览器拖动进度条：单段与多段 Range
     * 都由 Spring 根据返回的 Resource 自动完成，这里只提前拦下无法满足的范围。
     */
    @GetMapping("/media/{token}")
    public ResponseEntity<Resource> media(@PathVariable String token,
                                          @RequestHeader(value = HttpHeaders.RANGE, required = false) String range) {
        MediaFile file = mediaService.load(token);
        if (file == null) {
            return ResponseEntity.notFound().build();
        }
        MediaType contentType;
        try {
            contentType = MediaType.parseMediaType(file.contentType());
        } catch (Exception e) {
            return ResponseEntity.notFound().build();
        }
        if (range != null && !isSatisfiableRange(range, file.size())) {
            return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
                    .header(HttpHeaders.CONTENT_RANGE, "bytes */" + file.size())
                    .build();
        }
        Resource resource = new FileSystemResource(file.path());
        return ResponseEntity.ok()
                .contentType(contentType)
                .header(HttpHeaders.ACCEPT_RANGES, "bytes")
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable())
                .body(resource);
    }

    /**
     * 判断 Range 能否被满足。语法无法解析（例如 bytes=abc）或起点越界、范围颠倒时
     * 都返回 false 由上层回 416 空响应；否则交给 Spring 按 Range 输出 206。
     */
    static boolean isSatisfiableRange(String range, long total) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.RANGE, range);
        List<HttpRange> ranges;
        try {
            ranges = headers.getRange();
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (ranges.isEmpty()) {
            return false;
        }
        for (HttpRange r : ranges) {
            try {
                long start = r.getRangeStart(total);
                long end = r.getRangeEnd(total);
                if (total <= 0 || start < 0 || start >= total || start > end) {
                    return false;
                }
            } catch (IllegalArgumentException e) {
                return false;
            }
        }
        return true;
    }
}
