package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 通知查询行的扁平结构：通知字段 + 触发人名字 + 所属分享的标题来源 + 相关评论内容
 */
@Data
public class ShareNotificationRow {
    private Long id;
    private Long userId;
    private Integer type;
    private Long actorId;
    private Long shareId;
    private Long commentId;
    private Boolean isRead;
    private LocalDateTime createdAt;

    private String actorUsername;
    private String actorNickname;

    private Integer shareType;
    private String shareUrl;
    private String shareTitle;
    private String shareContent;

    /** 相关评论的内容；点赞通知为 null */
    private String commentContent;
}
