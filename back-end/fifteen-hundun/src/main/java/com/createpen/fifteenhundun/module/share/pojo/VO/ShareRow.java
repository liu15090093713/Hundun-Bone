package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据库查询行的扁平结构：share 字段 + 作者字段（author 前缀），由 Service 组装成 ShareVO
 */
@Data
public class ShareRow {
    private Long id;
    private Long userId;
    private Integer type;
    private String url;
    private String title;
    private String summary;
    private String content;
    private Integer status;
    private Integer likeCount;

    /** 未删除的评论数（含回复） */
    private Integer commentCount;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    private Long authorId;
    private String authorUsername;
    private String authorNickname;
    private String authorAvatarUrl;
}
