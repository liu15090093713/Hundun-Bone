package com.createpen.fifteenhundun.module.share.pojo.VO;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 一条通知：谁（actor）对你的哪条分享（shareId / shareTitle）做了什么（type），
 * 评论和回复通知另带内容摘要（excerpt）
 */
@Data
public class ShareNotificationVO {
    private Long id;
    /** 1-点赞 2-评论 3-回复 */
    private Integer type;
    private Boolean isRead;
    private LocalDateTime createdAt;
    private Actor actor = new Actor();
    private Long shareId;
    /** 分享的标题：链接取标题，纯文字取正文开头 */
    private String shareTitle;
    /** 相关评论 ID；点赞通知为 null */
    private Long commentId;
    /** 评论或回复的内容摘要；点赞通知为 null */
    private String excerpt;

    @Data
    public static class Actor {
        private Long id;
        private String username;
        private String nickname;
    }
}
