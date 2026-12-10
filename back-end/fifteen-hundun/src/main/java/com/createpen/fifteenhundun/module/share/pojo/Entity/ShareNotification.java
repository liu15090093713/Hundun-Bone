package com.createpen.fifteenhundun.module.share.pojo.Entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 站内通知：别人赞了你的分享、评论了你的分享、回复了你的评论。
 * 同一个人对同一条内容反复点赞不会重复产生通知（唯一键 + INSERT IGNORE）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShareNotification {

    public static final int TYPE_LIKE = 1;
    public static final int TYPE_COMMENT = 2;
    public static final int TYPE_REPLY = 3;

    private Long id;
    /** 接收人 */
    private Long userId;
    /** 1-点赞 2-评论 3-回复 */
    private Integer type;
    /** 触发人（点赞或评论的人） */
    private Long actorId;
    private Long shareId;
    /** 相关评论的 ID；点赞通知没有评论，固定为 0 */
    private Long commentId;
    private Boolean isRead;
    private LocalDateTime createdAt;
}
