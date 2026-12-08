package com.createpen.fifteenhundun.module.share.controller;

import com.createpen.fifteenhundun.common.anno.RequireRole;
import com.createpen.fifteenhundun.common.response.Result;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareVO;
import com.createpen.fifteenhundun.module.share.service.ShareService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.extern.slf4j.Slf4j;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_ADMIN;
import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_SUPER_ADMIN;

/**
 * 管理员的分享管理：查看已删除的分享并恢复。
 * 路径以 /admin 开头：LoginFilter 会先做管理员前缀校验，@RequireRole 再按数据库中的角色校验一次
 */
@Slf4j
@RestController
@RequestMapping("/admin/share")
@RequireRole({STATUS_ADMIN, STATUS_SUPER_ADMIN})
@Validated
public class ShareAdminController {

    private final ShareService shareService;

    public ShareAdminController(ShareService shareService) {
        this.shareService = shareService;
    }

    @GetMapping("/deleted")
    public Result<PageResult<ShareVO>> deleted(
            @RequestParam(defaultValue = "1") @Min(1) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
        return Result.success(shareService.deleted(page, size));
    }

    @PutMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable @Min(1) long id) {
        log.info("管理员恢复分享：shareId={}", id);
        shareService.restore(id);
        return Result.success();
    }
}
