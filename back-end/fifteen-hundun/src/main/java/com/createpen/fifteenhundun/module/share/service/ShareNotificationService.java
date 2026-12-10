package com.createpen.fifteenhundun.module.share.service;

import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationVO;

/**
 * 站内通知：被赞、被评论、被回复。
 * <p>
 * 约定：不通知自己的操作；回复只通知被回复的人；取消点赞、删除评论、删除分享会撤回对应通知。
 * onXxx 方法由点赞、评论、删除操作在各自的业务事务内调用，不单独开启事务。
 */
public interface ShareNotificationService {

    /** 当前用户的通知，新的在前 */
    PageResult<ShareNotificationVO> list(int page, int size);

    /** 当前用户的未读数 */
    long unreadCount();

    /** 把当前用户的某条通知标为已读 */
    void markRead(Long id);

    /** 把当前用户的通知全部标为已读 */
    void markAllRead();

    /** 有人点赞。recipientId 为分享作者；与自己无关或作者就是点赞人时不产生通知 */
    void onLiked(Long shareId, Long recipientId, Long actorId);

    /** 取消点赞：撤回之前产生的点赞通知 */
    void onUnliked(Long shareId, Long actorId);

    /** 有人发表评论。一级评论的 recipientId 为分享作者，回复的 recipientId 为被回复评论的作者 */
    void onCommented(ShareComment comment, Long recipientId);

    /** 评论被删除：撤回这条评论产生的通知 */
    void onCommentDeleted(Long commentId);

    /** 分享被删除：撤回与这条分享相关的全部通知 */
    void onShareDeleted(Long shareId);
}
