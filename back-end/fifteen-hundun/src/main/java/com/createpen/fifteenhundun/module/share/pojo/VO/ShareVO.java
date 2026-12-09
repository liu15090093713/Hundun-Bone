package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 分享列表/详情返回给前端的结构（作者信息已组装）
 */
@Data
public class ShareVO {

    private Long id;
    private Long userId;
    /** 1-链接分享 2-纯文字 */
    private Integer type;
    private String url;
    private String title;
    private String summary;
    private String content;
    private Integer likeCount;

    /** 未删除的评论数（含回复） */
    private Integer commentCount;
    /** 当前用户是否已点赞 */
    private Boolean liked;
    /** 当前用户是否已收藏 */
    private Boolean favorited;
    /** 发布时间 */
    private LocalDateTime createdAt;
    /** 发布后是否修改过 */
    private Boolean edited;
    /** 删除时间（仅已删除的分享有值，供管理员的"已删除"列表展示） */
    private LocalDateTime deletedAt;
    private Author author;

    @Data
    public static class Author {
        private Long id;
        private String username;
        private String nickname;
        private String avatarUrl;
    }
}
