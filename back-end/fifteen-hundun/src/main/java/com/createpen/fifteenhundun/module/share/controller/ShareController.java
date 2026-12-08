package com.createpen.fifteenhundun.module.share.controller;

import com.createpen.fifteenhundun.common.anno.RateLimit;
import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.share.pojo.DTO.SharePublishDTO;
import com.createpen.fifteenhundun.module.share.pojo.VO.LinkPreviewVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareReactionVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareVO;
import com.createpen.fifteenhundun.module.share.service.LinkPreviewService;
import com.createpen.fifteenhundun.module.share.service.ShareService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 分享接口。除链接预览外都要求登录（由 LoginFilter 统一拦截，/share 不在放行名单里）
 */
@Slf4j
@RestController
@RequestMapping("/share")
@Validated
public class ShareController {

    private final ShareService shareService;
    private final LinkPreviewService linkPreviewService;

    public ShareController(ShareService shareService, LinkPreviewService linkPreviewService) {
        this.shareService = shareService;
        this.linkPreviewService = linkPreviewService;
    }

    /** 时间流 */
    @GetMapping("/feed")
    public Result<PageResult<ShareVO>> feed(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return Result.success(shareService.feed(page, size));
    }

    /** 当前用户的收藏 */
    @GetMapping("/favorites")
    public Result<PageResult<ShareVO>> favorites(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return Result.success(shareService.favorites(page, size));
    }

    /** 某个用户的分享 */
    @GetMapping("/user/{userId}")
    public Result<PageResult<ShareVO>> byUser(
            @PathVariable @Min(1) long userId,
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return Result.success(shareService.byUser(userId, page, size));
    }

    /** 链接预览：抓取标题和简介，并提示是否有人分享过 */
    @RateLimit(count = 30, time = 60, key = "share:preview")
    @GetMapping("/preview")
    public Result<LinkPreviewVO> preview(@RequestParam("url") @NotBlank String url) {
        return Result.success(linkPreviewService.preview(url));
    }

    /** 发布。每个 IP 每小时最多 100 次（新用户冷静期在 Service 中判断） */
    @RateLimit(count = 100, time = 3600, key = "share:publish")
    @PostMapping
    public Result<ShareVO> publish(@Valid @RequestBody SharePublishDTO dto) {
        log.info("发布分享：type={}", dto.getType());
        return Result.success(shareService.publish(dto));
    }

    /** 作者修改自己的分享 */
    @PutMapping("/{id}")
    public Result<ShareVO> update(@PathVariable @Min(1) long id, @Valid @RequestBody SharePublishDTO dto) {
        return Result.success(shareService.update(id, dto));
    }

    /** 删除：作者本人或管理员 */
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable @Min(1) long id) {
        shareService.delete(id);
        return Result.success();
    }

    @PostMapping("/{id}/like")
    public Result<ShareReactionVO> like(@PathVariable @Min(1) long id) {
        return Result.success(shareService.toggleLike(id, true));
    }

    @DeleteMapping("/{id}/like")
    public Result<ShareReactionVO> unlike(@PathVariable @Min(1) long id) {
        return Result.success(shareService.toggleLike(id, false));
    }

    @PostMapping("/{id}/favorite")
    public Result<ShareReactionVO> favorite(@PathVariable @Min(1) long id) {
        return Result.success(shareService.toggleFavorite(id, true));
    }

    @DeleteMapping("/{id}/favorite")
    public Result<ShareReactionVO> unfavorite(@PathVariable @Min(1) long id) {
        return Result.success(shareService.toggleFavorite(id, false));
    }
}
