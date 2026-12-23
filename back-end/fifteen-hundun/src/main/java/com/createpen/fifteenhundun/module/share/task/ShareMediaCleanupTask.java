package com.createpen.fifteenhundun.module.share.task;

import com.createpen.fifteenhundun.module.share.service.ShareMediaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时清理超过 24 小时仍未发布的媒体（选了文件但最后没发出去的）。
 */
@Slf4j
@Component
public class ShareMediaCleanupTask {

    private final ShareMediaService mediaService;

    public ShareMediaCleanupTask(ShareMediaService mediaService) {
        this.mediaService = mediaService;
    }

    /** 每 30 分钟清理一次；启动 1 分钟后先跑一次 */
    @Scheduled(fixedDelay = 30 * 60 * 1000L, initialDelay = 60 * 1000L)
    public void cleanup() {
        try {
            int removed = mediaService.cleanupExpired();
            if (removed > 0) {
                log.info("清理了 {} 个未发布的媒体", removed);
            }
        } catch (Exception e) {
            log.warn("清理未发布媒体失败: {}", e.getMessage());
        }
    }
}
