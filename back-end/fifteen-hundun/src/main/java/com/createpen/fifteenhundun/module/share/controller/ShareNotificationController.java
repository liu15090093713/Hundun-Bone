package com.createpen.fifteenhundun.module.share.controller;

import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationVO;
import com.createpen.fifteenhundun.module.share.service.ShareNotificationService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 站内通知接口。要求登录（由 LoginFilter 统一拦截，/share 不在放行名单里）
 */
@RestController
@RequestMapping("/share/notifications")
@Validated
public class ShareNotificationController {

    private final ShareNotificationService notificationService;

    public ShareNotificationController(ShareNotificationService notificationService) {
        this.notificationService = notificationService;
    }

    /** 当前用户的通知，新的在前 */
    @GetMapping
    public Result<PageResult<ShareNotificationVO>> list(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return Result.success(notificationService.list(page, size));
    }

    /** 当前用户的未读数（顶栏铃铛定时请求） */
    @GetMapping("/unread-count")
    public Result<Long> unreadCount() {
        return Result.success(notificationService.unreadCount());
    }

    /** 点开某条通知后，把它标为已读 */
    @PutMapping("/{id}/read")
    public Result<Void> markRead(@PathVariable @Min(1) long id) {
        notificationService.markRead(id);
        return Result.success();
    }

    /** 全部标为已读 */
    @PutMapping("/read-all")
    public Result<Void> markAllRead() {
        notificationService.markAllRead();
        return Result.success();
    }
}
