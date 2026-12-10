package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.module.share.mapper.ShareNotificationMapper;
import com.createpen.fifteenhundun.module.share.pojo.Entity.Share;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationRow;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareNotificationVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;

import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification.TYPE_COMMENT;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification.TYPE_LIKE;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareNotification.TYPE_REPLY;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 站内通知：列表与已读、何时产生通知、何时撤回
 */
class ShareNotificationServiceImplTest {

    private final ShareNotificationMapper mapper = mock(ShareNotificationMapper.class);
    private final ShareNotificationServiceImpl service = new ShareNotificationServiceImpl(mapper);

    @BeforeEach
    void login() {
        BaseContext.setCurrentId(7L);
    }

    @AfterEach
    void logout() {
        BaseContext.clearAll();
    }

    private static ShareNotificationRow row(long id, int type, boolean read, Integer shareType, String title,
                                            String url, String content, Long commentId, String comment) {
        ShareNotificationRow r = new ShareNotificationRow();
        r.setId(id);
        r.setUserId(7L);
        r.setType(type);
        r.setActorId(2L);
        r.setShareId(100L);
        r.setCommentId(commentId);
        r.setIsRead(read);
        r.setCreatedAt(LocalDateTime.of(2026, 12, 10, 9, 30));
        r.setActorUsername("alice");
        r.setActorNickname("阿渡");
        r.setShareType(shareType);
        r.setShareTitle(title);
        r.setShareUrl(url);
        r.setShareContent(content);
        r.setCommentContent(comment);
        return r;
    }

    private static ShareNotification inserted(ShareNotificationMapper mapper) {
        ArgumentCaptor<ShareNotification> captor = ArgumentCaptor.forClass(ShareNotification.class);
        verify(mapper).insertIgnore(captor.capture());
        return captor.getValue();
    }

    // ---------- 列表与已读 ----------

    @Test
    void listReturnsNewestFirstWithPagination() {
        when(mapper.countByUser(7L)).thenReturn(21L);
        when(mapper.selectByUser(7L, 20, 20)).thenReturn(List.of(row(1, TYPE_LIKE, false, Share.TYPE_LINK,
                "一个好项目", "https://example.com", null, 0L, null)));

        var page = service.list(2, 20);

        assertEquals(2, page.page());
        assertEquals(20, page.size());
        assertEquals(21L, page.total());
        assertFalse(page.hasMore());
        assertEquals(1, page.list().size());
    }

    @Test
    void pageSizeIsCappedAndInvalidPageFallsBackToFirst() {
        when(mapper.countByUser(7L)).thenReturn(0L);

        var page = service.list(0, 999);

        verify(mapper).selectByUser(7L, 0, 50);
        assertEquals(1, page.page());
        assertEquals(50, page.size());
        assertTrue(page.list().isEmpty());
    }

    @Test
    void linkNotificationShowsTitleAndActorWithoutExcerpt() {
        when(mapper.countByUser(7L)).thenReturn(1L);
        when(mapper.selectByUser(7L, 0, 20)).thenReturn(List.of(row(1, TYPE_LIKE, true, Share.TYPE_LINK,
                "一个好项目", "https://example.com", "推荐语", 0L, null)));

        ShareNotificationVO vo = service.list(1, 20).list().get(0);

        assertEquals(TYPE_LIKE, vo.getType());
        assertTrue(vo.getIsRead());
        assertEquals("一个好项目", vo.getShareTitle());
        assertEquals(100L, vo.getShareId());
        assertEquals("阿渡", vo.getActor().getNickname());
        assertEquals("alice", vo.getActor().getUsername());
        assertNull(vo.getCommentId());
        assertNull(vo.getExcerpt());
    }

    @Test
    void linkWithoutTitleFallsBackToUrlAndTextShareShowsItsOpening() {
        when(mapper.countByUser(7L)).thenReturn(2L);
        when(mapper.selectByUser(7L, 0, 20)).thenReturn(List.of(
                row(1, TYPE_LIKE, false, Share.TYPE_LINK, "  ", "https://example.com/a", null, 0L, null),
                row(2, TYPE_COMMENT, false, Share.TYPE_TEXT, null, null, "第一行\n第二行 很长很长", 9L, "  写得\n不错  ")));

        List<ShareNotificationVO> list = service.list(1, 20).list();

        assertEquals("https://example.com/a", list.get(0).getShareTitle());
        assertEquals("第一行 第二行 很长很长", list.get(1).getShareTitle());
        assertEquals(9L, list.get(1).getCommentId());
        // 摘要压掉换行和首尾空格
        assertEquals("写得 不错", list.get(1).getExcerpt());
    }

    @Test
    void unreadCountBelongsToCurrentUser() {
        when(mapper.countUnread(7L)).thenReturn(3L);
        assertEquals(3L, service.unreadCount());
    }

    @Test
    void markReadOnlyTouchesOwnNotification() {
        service.markRead(5L);
        verify(mapper).markRead(5L, 7L);
    }

    @Test
    void markReadIgnoresInvalidId() {
        service.markRead(null);
        service.markRead(0L);
        verify(mapper, never()).markRead(anyLong(), anyLong());
    }

    @Test
    void markAllReadBelongsToCurrentUser() {
        service.markAllRead();
        verify(mapper).markAllRead(7L);
    }

    @Test
    void readingNotificationsRequiresLogin() {
        BaseContext.clearAll();
        assertThrows(InsufficientPermissionsException.class, service::unreadCount);
        assertThrows(InsufficientPermissionsException.class, () -> service.list(1, 20));
        assertThrows(InsufficientPermissionsException.class, () -> service.markRead(1L));
        assertThrows(InsufficientPermissionsException.class, service::markAllRead);
    }

    // ---------- 产生通知 ----------

    @Test
    void likingNotifiesTheShareAuthorOnce() {
        service.onLiked(100L, 8L, 7L);

        ShareNotification n = inserted(mapper);
        assertEquals(8L, n.getUserId());
        assertEquals(TYPE_LIKE, n.getType());
        assertEquals(7L, n.getActorId());
        assertEquals(100L, n.getShareId());
        // 点赞没有评论，comment_id 固定为 0 才能参与唯一键
        assertEquals(0L, n.getCommentId());
        assertFalse(n.getIsRead());
        assertNotNull(n.getCreatedAt());
    }

    @Test
    void likingYourOwnShareOrIncompleteDataProducesNoNotification() {
        service.onLiked(100L, 7L, 7L);
        service.onLiked(null, 8L, 7L);
        service.onLiked(100L, null, 7L);
        service.onLiked(100L, 8L, null);

        verify(mapper, never()).insertIgnore(any());
    }

    @Test
    void topLevelCommentNotifiesShareAuthorAsComment() {
        ShareComment comment = new ShareComment(9L, 100L, 7L, null, null, "不错", 1, null, null);

        service.onCommented(comment, 8L);

        ShareNotification n = inserted(mapper);
        assertEquals(TYPE_COMMENT, n.getType());
        assertEquals(8L, n.getUserId());
        assertEquals(9L, n.getCommentId());
        assertFalse(n.getIsRead());
    }

    @Test
    void replyNotifiesTheRepliedPersonAsReply() {
        ShareComment reply = new ShareComment(10L, 100L, 7L, 9L, 8L, "同意", 1, null, null);

        service.onCommented(reply, 8L);

        ShareNotification n = inserted(mapper);
        assertEquals(TYPE_REPLY, n.getType());
        assertEquals(8L, n.getUserId());
        assertEquals(10L, n.getCommentId());
    }

    @Test
    void commentingOnYourOwnShareProducesNoNotification() {
        service.onCommented(new ShareComment(9L, 100L, 7L, null, null, "自己顶一下", 1, null, null), 7L);
        service.onCommented(null, 8L);

        verify(mapper, never()).insertIgnore(any());
    }

    // ---------- 撤回通知 ----------

    @Test
    void unlikingWithdrawsTheLikeNotification() {
        service.onUnliked(100L, 7L);
        verify(mapper).deleteLike(100L, 7L);

        service.onUnliked(null, 7L);
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void deletingCommentOrShareWithdrawsRelatedNotifications() {
        service.onCommentDeleted(9L);
        verify(mapper).deleteByComment(9L);

        service.onShareDeleted(100L);
        verify(mapper).deleteByShare(100L);

        service.onCommentDeleted(0L);
        service.onShareDeleted(null);
        verifyNoMoreInteractions(mapper);
    }

    // ---------- 工具 ----------

    @Test
    void clipSqueezesWhitespaceAndTruncates() {
        // 连续的空白（含换行、制表符）压成一个空格，首尾去掉
        assertEquals("a b c", ShareNotificationServiceImpl.clip("  a \n b\t c ", 10));
        assertEquals("abcdefghij…", ShareNotificationServiceImpl.clip("abcdefghijklmnop", 10));
        assertNull(ShareNotificationServiceImpl.clip(null, 10));
        assertNull(ShareNotificationServiceImpl.clip("   ", 10));
    }
}
