package com.createpen.fifteenhundun.module.share.pojo.Entity;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 一条分享：链接 + 推荐语，或纯文字
 */
@Data
@AllArgsConstructor
@NoArgsConstructor
public class Share {

    public static final int TYPE_LINK = 1;
    public static final int TYPE_TEXT = 2;

    public static final int STATUS_NORMAL = 1;
    public static final int STATUS_DELETED = 0;

    private Long id;
    /** 发布者ID */
    private Long userId;
    /** 1-链接分享 2-纯文字 */
    private Integer type;
    /** 链接（type=1 时必填） */
    private String url;
    /** 链接标题（自动抓取，可修改） */
    private String title;
    /** 链接简介（自动抓取，可修改） */
    private String summary;
    /** 推荐语（type=1，最多500字）或正文（type=2，最多2000字） */
    private String content;
    /** 1-正常 0-已删除 */
    private Integer status;
    /** 点赞数（冗余计数，真实数据在 share_like） */
    private Integer likeCount;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public boolean isLink() {
        return type != null && type == TYPE_LINK;
    }
}
