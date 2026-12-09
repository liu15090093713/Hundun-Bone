package com.createpen.fifteenhundun.module.share.pojo.Entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 分享评论。两层结构：parentId 为空是一级评论，否则是对一级评论的回复
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ShareComment {

    public static final int STATUS_NORMAL = 1;
    public static final int STATUS_DELETED = 0;

    private Long id;
    private Long shareId;
    private Long userId;
    /** 被回复的一级评论；一级评论自身为 null */
    private Long parentId;
    /** 被回复人的用户 ID；仅回复时有值 */
    private Long replyToUserId;
    private String content;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
