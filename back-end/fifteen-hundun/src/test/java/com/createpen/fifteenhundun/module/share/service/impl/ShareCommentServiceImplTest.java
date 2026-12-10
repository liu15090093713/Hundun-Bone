package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.common.exception.MyException.ShareException;
import com.createpen.fifteenhundun.module.share.mapper.ShareCommentMapper;
import com.createpen.fifteenhundun.module.share.mapper.ShareMapper;
import com.createpen.fifteenhundun.module.share.pojo.DTO.ShareCommentDTO;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareCommentRow;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import com.createpen.fifteenhundun.module.share.service.ShareNotificationService;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * 评论：两层结构、权限与冷静期
 */
class ShareCommentServiceImplTest {

    private final ShareCommentMapper commentMapper = mock(ShareCommentMapper.class);
    private final ShareMapper shareMapper = mock(ShareMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ShareNotificationService notificationService = mock(ShareNotificationService.class);
    private final ShareCommentServiceImpl service = new ShareCommentServiceImpl(commentMapper, shareMapper, userMapper, notificationService);

    @BeforeEach
    void setUp() {
        BaseContext.setCurrentId(7L);
    }

    @AfterEach
    void tearDown() {
        BaseContext.clearAll();
    }

    private static ShareRow share(int status) {
        ShareRow row = new ShareRow();
        row.setId(100L);
        row.setUserId(1L);
        row.setStatus(status);
        return row;
    }

    private static User user(long id, int status) {
        User u = new User();
        u.setId(id);
        u.setStatus(status);
        u.setCreatedAt(LocalDateTime.now().minusDays(1));
        return u;
    }

    private static ShareCommentRow comment(long id, Long parentId, long userId, int status, boolean edited) {
        ShareCommentRow row = new ShareCommentRow();
        row.setId(id);
        row.setShareId(100L);
        row.setUserId(userId);
        row.setParentId(parentId);
        row.setContent("评论 " + id);
        row.setStatus(status);
        row.setCreatedAt(LocalDateTime.of(2026, 12, 9, 10, 0));
        row.setUpdatedAt(edited ? LocalDateTime.of(2026, 12, 9, 11, 0) : null);
        row.setAuthorUsername("user" + userId);
        row.setAuthorNickname("用户" + userId);
        return row;
    }

    private void givenComments(ShareCommentRow... rows) {
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));
        when(commentMapper.selectByShareId(100L)).thenReturn(java.util.List.of(rows));
        when(commentMapper.countByShareId(100L)).thenReturn((int) java.util.Arrays.stream(rows).filter(r -> r.getStatus() == 1).count());
    }

    @Test
    void listNestsRepliesUnderTheirParentInTimeOrder() {
        givenComments(
                comment(1, null, 2, 1, false),
                comment(2, 1L, 3, 1, false),
                comment(3, null, 4, 1, true),
                comment(4, 1L, 5, 1, false));

        var tree = service.list(100L);

        assertEquals(2, tree.size());
        assertEquals(1L, tree.get(0).getId());
        assertEquals(2, tree.get(0).getReplies().size());
        assertEquals(2L, tree.get(0).getReplies().get(0).getId());
        assertEquals(4L, tree.get(0).getReplies().get(1).getId());
        // 前端靠 parentId 区分回复；缺了它，新发的回复会被当成一级评论
        assertEquals(1L, tree.get(0).getReplies().get(0).getParentId());
        assertNull(tree.get(0).getParentId());
        assertTrue(tree.get(1).getEdited());
        assertEquals(4, tree.get(0).getTotal());
    }

    @Test
    void deletedTopLevelCommentIsHiddenWithoutRepliesAndKeptAsPlaceholderWithReplies() {
        // 1 已删除且没有回复 → 不显示；2 已删除但有回复 → 保留占位
        givenComments(comment(1, null, 2, 0, false), comment(2, null, 3, 0, false), comment(3, 2L, 4, 1, false));

        var tree = service.list(100L);

        assertEquals(1, tree.size());
        assertEquals(2L, tree.get(0).getId());
        assertTrue(tree.get(0).getDeleted());
        assertEquals(1, tree.get(0).getReplies().size());
    }

    @Test
    void deletedRepliesAreNotShown() {
        givenComments(comment(1, null, 2, 1, false), comment(2, 1L, 3, 0, false));

        var tree = service.list(100L);

        assertTrue(tree.get(0).getReplies().isEmpty());
        assertEquals(1, tree.get(0).getTotal());
    }

    @Test
    void commentsOfDeletedShareCannotBeRead() {
        when(shareMapper.selectRowById(100L)).thenReturn(share(0));
        assertThrows(ShareException.class, () -> service.list(100L));
    }

    @Test
    void addTrimsContentAndStoresTopLevelComment() {
        givenInsertSucceeds();
        userMapperReturns(user(7, 1));
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));

        service.add(100L, new ShareCommentDTO(null, "  说得不错  "));

        ArgumentCaptor<ShareComment> captor = ArgumentCaptor.forClass(ShareComment.class);
        verify(commentMapper).insert(captor.capture());
        ShareComment saved = captor.getValue();
        assertEquals("说得不错", saved.getContent());
        assertNull(saved.getParentId());
        assertEquals(7L, saved.getUserId());
        assertEquals(100L, saved.getShareId());
        assertEquals(1, saved.getStatus());
        // 一级评论：接收人是分享作者（1）
        verify(notificationService).onCommented(any(), eq(1L));
    }

    @Test
    void replyPointsToTopLevelCommentAndRecordsWhoIsReplied() {
        givenInsertSucceeds();
        userMapperReturns(user(7, 1));
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));
        ShareCommentRow parent = comment(1, null, 2, 1, false);
        when(commentMapper.selectById(1L)).thenReturn(parent);

        service.add(100L, new ShareCommentDTO(1L, "回复你"));

        ArgumentCaptor<ShareComment> captor = ArgumentCaptor.forClass(ShareComment.class);
        verify(commentMapper).insert(captor.capture());
        assertEquals(1L, captor.getValue().getParentId());
        assertEquals(2L, captor.getValue().getReplyToUserId());
        // 回复：接收人是被回复评论的作者（2），不是分享作者
        verify(notificationService).onCommented(any(), eq(2L));
    }

    @Test
    void replyingToYourOwnCommentDoesNotRecordReplyTarget() {
        givenInsertSucceeds();
        userMapperReturns(user(7, 1));
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));
        when(commentMapper.selectById(1L)).thenReturn(comment(1, null, 7, 1, false));

        service.add(100L, new ShareCommentDTO(1L, "补充一句"));

        ArgumentCaptor<ShareComment> captor = ArgumentCaptor.forClass(ShareComment.class);
        verify(commentMapper).insert(captor.capture());
        assertNull(captor.getValue().getReplyToUserId());
        // 回复自己的评论：接收人是自己，交给通知服务忽略
        verify(notificationService).onCommented(any(), eq(7L));
    }

    @Test
    void cannotReplyToAReply() {
        userMapperReturns(user(7, 1));
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));
        when(commentMapper.selectById(2L)).thenReturn(comment(2, 1L, 3, 1, false));

        assertThrows(ShareException.class, () -> service.add(100L, new ShareCommentDTO(2L, "回复的回复")));
        verify(commentMapper, never()).insert(any());
    }

    @Test
    void commentOfAnotherShareIsRejected() {
        userMapperReturns(user(7, 1));
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));
        ShareCommentRow foreign = comment(9, null, 3, 1, false);
        foreign.setShareId(200L);
        when(commentMapper.selectById(9L)).thenReturn(foreign);

        assertThrows(ShareException.class, () -> service.add(100L, new ShareCommentDTO(9L, "串了")));
    }

    @Test
    void blankOrTooLongContentIsRejected() {
        userMapperReturns(user(7, 1));
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));

        assertThrows(ShareException.class, () -> service.add(100L, new ShareCommentDTO(null, "   ")));
        assertThrows(ShareException.class, () -> service.add(100L, new ShareCommentDTO(null, "字".repeat(501))));
        verify(commentMapper, never()).insert(any());
    }

    @Test
    void newUserIsInCooldown() {
        User fresh = user(7, 1);
        fresh.setCreatedAt(LocalDateTime.now());
        userMapperReturns(fresh);
        when(shareMapper.selectRowById(100L)).thenReturn(share(1));

        assertThrows(ShareException.class, () -> service.add(100L, new ShareCommentDTO(null, "刚注册")));
        verify(commentMapper, never()).insert(any());
    }

    @Test
    void onlyAuthorCanEditTheirComment() {
        assertThrows(ShareException.class, () -> service.update(100L, 1L, new ShareCommentDTO(null, "改")));
        verify(commentMapper, never()).updateContent(anyLong(), anyString(), any());
    }

    @Test
    void authorCanEditAndItIsMarkedAsEdited() {
        givenComments(comment(1, null, 7, 1, true));
        when(commentMapper.selectById(1L)).thenReturn(comment(1, null, 7, 1, false));

        service.update(100L, 1L, new ShareCommentDTO(null, "改过的内容"));

        verify(commentMapper).updateContent(eq(1L), eq("改过的内容"), any());
    }

    @Test
    void authorCanDeleteOwnComment() {
        when(commentMapper.selectById(1L)).thenReturn(comment(1, null, 7, 1, false));

        service.delete(100L, 1L);

        verify(commentMapper).softDelete(eq(1L), any());
        // 删除评论时撤回它产生的通知
        verify(notificationService).onCommentDeleted(1L);
    }

    @Test
    void shareAuthorCannotDeleteSomeoneElsesCommentButAdminCan() {
        // 分享作者是 7；评论作者是 2。7 不是管理员 → 不能删
        when(commentMapper.selectById(1L)).thenReturn(comment(1, null, 2, 1, false));
        userMapperReturns(user(7, 1));
        assertThrows(InsufficientPermissionsException.class, () -> service.delete(100L, 1L));

        // 7 是管理员 → 可以删
        userMapperReturns(user(7, 2));
        service.delete(100L, 1L);
        verify(commentMapper).softDelete(eq(1L), any());
    }

    @Test
    void deletingTwiceIsHarmless() {
        when(commentMapper.selectById(1L)).thenReturn(comment(1, null, 7, 0, false));
        service.delete(100L, 1L);
        verify(commentMapper, never()).softDelete(anyLong(), any());
        verify(notificationService, never()).onCommentDeleted(any());
    }

    @Test
    void replyTargetNamePrefersNickname() {
        givenComments(comment(1, null, 2, 1, false));
        ShareCommentRow reply = comment(2, 1L, 3, 1, false);
        reply.setReplyToUserId(2L);
        reply.setReplyToUsername("user2");
        reply.setReplyToNickname("阿渡");
        when(commentMapper.selectByShareId(100L)).thenReturn(java.util.List.of(comment(1, null, 2, 1, false), reply));

        var tree = service.list(100L);
        assertEquals("阿渡", tree.get(0).getReplies().get(0).getReplyToName());
    }

    /** 模拟数据库：插入后回填主键；随后读取整棵树时能读到这条新评论（回复时连同它的一级评论一起返回） */
    private final java.util.concurrent.atomic.AtomicReference<Long> insertedParent = new java.util.concurrent.atomic.AtomicReference<>();

    private void givenInsertSucceeds() {
        doAnswer(inv -> {
            ShareComment saved = inv.getArgument(0);
            saved.setId(5L);
            insertedParent.set(saved.getParentId());
            return 1;
        }).when(commentMapper).insert(any());
        when(commentMapper.selectByShareId(100L)).thenAnswer(inv -> {
            if (insertedParent.get() == null) {
                return java.util.List.of(comment(5, null, 7, 1, false));
            }
            return java.util.List.of(comment(1, null, 2, 1, false), comment(5, insertedParent.get(), 7, 1, false));
        });
    }

    private void userMapperReturns(User user) {
        when(userMapper.selectUserById(7L)).thenReturn(user);
    }
}
