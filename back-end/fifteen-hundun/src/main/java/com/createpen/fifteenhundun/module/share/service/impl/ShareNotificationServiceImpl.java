package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.module.share.mapper.ShareNotificationMapper;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationRow;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationVO;
import com.createpen.fifteenhundun.module.share.service.ShareNotificationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import static com.createpen.fifteenhundun.module.share.pojo.Entity.Share.TYPE_LINK;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification.TYPE_COMMENT;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification.TYPE_LIKE;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification.TYPE_REPLY;

/**
 * 站内通知：列表 / 未读数 / 已读，以及由点赞、评论、删除触发的写入与撤回
 */
@Service
public class ShareNotificationServiceImpl implements ShareNotificationService {

    static final int MAX_PAGE_SIZE = 50;
    /** 分享标题在通知里的最大长度 */
    static final int TITLE_MAX = 40;
    /** 评论内容摘要的最大长度 */
    static final int EXCERPT_MAX = 80;
    /** 点赞通知没有评论，comment_id 固定为 0（参与唯一键，不能为 NULL） */
    private static final long NO_COMMENT = 0L;

    private final ShareNotificationMapper notificationMapper;

    public ShareNotificationServiceImpl(ShareNotificationMapper notificationMapper) {
        this.notificationMapper = notificationMapper;
    }

    // ---------- 查询与已读 ----------

    @Override
    public PageResult<ShareNotificationVO> list(int page, int size) {
        Long userId = currentUserId();
        int p = Math.max(1, page);
        int s = Math.max(1, Math.min(MAX_PAGE_SIZE, size));
        long total = notificationMapper.countByUser(userId);
        List<ShareNotificationRow> rows = notificationMapper.selectByUser(userId, (p - 1) * s, s);
        List<ShareNotificationVO> list = rows == null ? List.of()
                : rows.stream().map(ShareNotificationServiceImpl::toVO).toList();
        return new PageResult<>(p, s, total, (long) p * s < total, list);
    }

    @Override
    public long unreadCount() {
        return notificationMapper.countUnread(currentUserId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markRead(Long id) {
        Long userId = currentUserId();
        if (id == null || id <= 0) {
            return;
        }
        // 只能标记自己的通知；不是自己的 id 不报错，静默忽略
        notificationMapper.markRead(id, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markAllRead() {
        notificationMapper.markAllRead(currentUserId());
    }

    // ---------- 写入与撤回（在点赞、评论、删除的业务事务内调用） ----------

    @Override
    public void onLiked(Long shareId, Long recipientId, Long actorId) {
        if (!notifiable(shareId, recipientId, actorId)) {
            return;
        }
        notificationMapper.insertIgnore(newNotification(recipientId, TYPE_LIKE, actorId, shareId, NO_COMMENT));
    }

    @Override
    public void onUnliked(Long shareId, Long actorId) {
        if (shareId == null || actorId == null) {
            return;
        }
        notificationMapper.deleteLike(shareId, actorId);
    }

    @Override
    public void onCommented(ShareComment comment, Long recipientId) {
        if (comment == null || !notifiable(comment.getShareId(), recipientId, comment.getUserId())) {
            return;
        }
        int type = comment.getParentId() == null ? TYPE_COMMENT : TYPE_REPLY;
        notificationMapper.insertIgnore(newNotification(
                recipientId, type, comment.getUserId(), comment.getShareId(), comment.getId()));
    }

    @Override
    public void onCommentDeleted(Long commentId) {
        if (commentId == null || commentId <= 0) {
            return;
        }
        notificationMapper.deleteByComment(commentId);
    }

    @Override
    public void onShareDeleted(Long shareId) {
        if (shareId == null || shareId <= 0) {
            return;
        }
        notificationMapper.deleteByShare(shareId);
    }

    // ---------- 内部工具 ----------

    private static ShareNotification newNotification(long recipientId, int type, long actorId, long shareId, long commentId) {
        ShareNotification n = new ShareNotification();
        n.setUserId(recipientId);
        n.setType(type);
        n.setActorId(actorId);
        n.setShareId(shareId);
        n.setCommentId(commentId);
        n.setIsRead(false);
        n.setCreatedAt(LocalDateTime.now());
        return n;
    }

    /** 要产生通知，必须有完整的对象，并且接收人不能是触发人自己 */
    private static boolean notifiable(Long shareId, Long recipientId, Long actorId) {
        return shareId != null && shareId > 0
                && recipientId != null && recipientId > 0
                && actorId != null && actorId > 0
                && !Objects.equals(recipientId, actorId);
    }

    private static ShareNotificationVO toVO(ShareNotificationRow row) {
        ShareNotificationVO vo = new ShareNotificationVO();
        vo.setId(row.getId());
        vo.setType(row.getType());
        vo.setIsRead(Boolean.TRUE.equals(row.getIsRead()));
        vo.setCreatedAt(row.getCreatedAt());
        vo.setShareId(row.getShareId());
        vo.setShareTitle(shareTitle(row));
        ShareNotificationVO.Actor actor = new ShareNotificationVO.Actor();
        actor.setId(row.getActorId());
        actor.setUsername(row.getActorUsername());
        actor.setNickname(row.getActorNickname());
        vo.setActor(actor);
        if (row.getCommentId() != null && row.getCommentId() > 0) {
            vo.setCommentId(row.getCommentId());
            vo.setExcerpt(clip(row.getCommentContent(), EXCERPT_MAX));
        }
        return vo;
    }

    /** 链接分享取标题（没有标题时取网址），纯文字分享取正文开头 */
    static String shareTitle(ShareNotificationRow row) {
        String title;
        if (Objects.equals(row.getShareType(), TYPE_LINK)) {
            title = row.getShareTitle() != null && !row.getShareTitle().isBlank() ? row.getShareTitle() : row.getShareUrl();
        } else {
            title = row.getShareContent();
        }
        String clipped = clip(title, TITLE_MAX);
        return clipped != null ? clipped : "（内容已删除）";
    }

    /** 压掉换行和多余空格后截断，超长时在末尾加省略号 */
    static String clip(String text, int max) {
        if (text == null) {
            return null;
        }
        String squeezed = text.strip().replaceAll("\\s+", " ");
        if (squeezed.isEmpty()) {
            return null;
        }
        return squeezed.length() > max ? squeezed.substring(0, max) + "…" : squeezed;
    }

    private static Long currentUserId() {
        Long id = BaseContext.getCurrentId();
        if (id == null || id <= 0) {
            throw new InsufficientPermissionsException("未登录或登录已过期");
        }
        return id;
    }
}
