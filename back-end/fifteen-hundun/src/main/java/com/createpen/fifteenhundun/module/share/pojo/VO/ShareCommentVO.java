package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 一条评论。回复放在 replies 里（只有两层，回复没有自己的 replies）
 */
@Data
public class ShareCommentVO {
    private Long id;
    private Long shareId;
    private Long userId;
    /** 被回复的一级评论 ID；一级评论自身为 null。前端靠它区分回复 */
    private Long parentId;
    private String content;
    private LocalDateTime createdAt;
    private Boolean edited;
    /** 已删除：一级评论下面还有回复时，前端显示"评论已删除"占位 */
    private Boolean deleted;
    /** 被回复人的名字；仅回复时有值 */
    private String replyToName;
    private Author author = new Author();
    private List<ShareCommentVO> replies = new ArrayList<>();
    /** 这条分享下未删除的评论总数（含回复） */
    private Integer total;

    @Data
    public static class Author {
        private Long id;
        private String username;
        private String nickname;
    }
}
