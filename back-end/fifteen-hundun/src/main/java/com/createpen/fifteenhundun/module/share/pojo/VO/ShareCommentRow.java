package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评论表的查询结果（带评论人信息），只在服务层内部使用
 */
@Data
public class ShareCommentRow {
    private Long id;
    private Long shareId;
    private Long userId;
    private Long parentId;
    private Long replyToUserId;
    private String content;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private String authorUsername;
    private String authorNickname;
    private String replyToUsername;
    private String replyToNickname;
}
