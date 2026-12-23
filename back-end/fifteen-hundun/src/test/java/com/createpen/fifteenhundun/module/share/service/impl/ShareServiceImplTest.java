package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.common.exception.MyException.ShareException;
import com.createpen.fifteenhundun.module.share.mapper.ShareMapper;
import com.createpen.fifteenhundun.module.share.mapper.ShareReactionMapper;
import com.createpen.fifteenhundun.module.share.pojo.DTO.SharePublishDTO;
import com.createpen.fifteenhundun.module.share.pojo.Entity.Share;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareMedia;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareMediaVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareReactionVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import com.createpen.fifteenhundun.module.share.service.ShareMediaService;
import com.createpen.fifteenhundun.module.share.service.ShareNotificationService;
import com.createpen.fifteenhundun.module.share.service.ShareService;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_ADMIN;
import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_USER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 分享业务规则：冷静期、内容校验、作者/管理员权限、点赞幂等
 */
class ShareServiceImplTest {

    private final ShareMapper shareMapper = mock(ShareMapper.class);
    private final ShareReactionMapper reactionMapper = mock(ShareReactionMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final ShareNotificationService notificationService = mock(ShareNotificationService.class);
    private final ShareMediaService mediaService = mock(ShareMediaService.class);
    private final ShareService service = new ShareServiceImpl(shareMapper, reactionMapper, userMapper, notificationService, mediaService);

    @BeforeEach
    void login() {
        BaseContext.setCurrentId(7L);
        BaseContext.setCurrentUsername("alice");
    }

    @AfterEach
    void logout() {
        BaseContext.clearAll();
    }

    private static User user(long id, int status, LocalDateTime createdAt) {
        User u = new User();
        u.setId(id);
        u.setUsername("u" + id);
        u.setStatus(status);
        u.setCreatedAt(createdAt);
        return u;
    }

    private static ShareRow row(long id, long userId, int status) {
        ShareRow r = new ShareRow();
        r.setId(id);
        r.setUserId(userId);
        r.setType(Share.TYPE_LINK);
        r.setStatus(status);
        r.setLikeCount(0);
        r.setCreatedAt(LocalDateTime.now());
        r.setAuthorId(userId);
        r.setAuthorUsername("u" + userId);
        return r;
    }

    private static SharePublishDTO linkDto(String url, String comment) {
        return new SharePublishDTO(Share.TYPE_LINK, url, null, null, comment, null);
    }

    private static ShareMedia media(long id, long userId, String token, Long shareId, int type) {
        ShareMedia m = new ShareMedia();
        m.setId(id);
        m.setUserId(userId);
        m.setToken(token);
        m.setShareId(shareId);
        m.setType(type);
        m.setContentType(type == ShareMedia.TYPE_IMAGE ? "image/png" : "video/mp4");
        m.setFileSize(128L);
        m.setSortOrder(0);
        return m;
    }

    private static ShareMediaVO mediaVO(String token, int type) {
        ShareMediaVO vo = new ShareMediaVO();
        vo.setToken(token);
        vo.setType(type);
        vo.setUrl("/api/media/" + token);
        return vo;
    }

    // ---------- 冷静期 ----------

    @Test
    void accountYoungerThanTenMinutesCannotPublish() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusMinutes(3)));

        assertThrows(ShareException.class, () -> service.publish(linkDto("https://example.com", "很好用")));
        verify(shareMapper, never()).insertShare(any());
    }

    @Test
    void accountOlderThanTenMinutesCanPublish() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusHours(1)));
        org.mockito.Mockito.doAnswer(inv -> {
            ((Share) inv.getArgument(0)).setId(100L);
            return null;
        }).when(shareMapper).insertShare(any());
        when(shareMapper.selectRowById(100L)).thenReturn(row(100, 7, Share.STATUS_NORMAL));

        assertEquals(100L, service.publish(linkDto("https://example.com", "很好用")).getId());
    }

    // ---------- 内容校验 ----------

    @Test
    void linkShareNeedsUrlAndComment() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));

        assertThrows(ShareException.class, () -> service.publish(linkDto(null, "很好用")));
        assertThrows(ShareException.class, () -> service.publish(linkDto("https://example.com", "   ")));
        assertThrows(ShareException.class, () -> service.publish(linkDto("ftp://example.com", "很好用")));
        assertThrows(ShareException.class, () -> service.publish(linkDto("https://example.com", "字".repeat(501))));
        verify(shareMapper, never()).insertShare(any());
    }

    @Test
    void textShareIgnoresLinkFieldsAndNeedsContent() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(anyLong())).thenReturn(row(1, 7, Share.STATUS_NORMAL));
        org.mockito.Mockito.doAnswer(inv -> {
            ((Share) inv.getArgument(0)).setId(1L);
            return null;
        }).when(shareMapper).insertShare(any());

        assertThrows(ShareException.class,
                () -> service.publish(new SharePublishDTO(Share.TYPE_TEXT, "https://example.com", "t", "s", "  ", null)));

        service.publish(new SharePublishDTO(Share.TYPE_TEXT, "https://example.com", "t", "s", "一段纯文字", null));
        ArgumentCaptor<Share> captor = ArgumentCaptor.forClass(Share.class);
        verify(shareMapper).insertShare(captor.capture());
        assertNull(captor.getValue().getUrl(), "纯文字分享不应保存链接");
        assertNull(captor.getValue().getTitle());
        assertEquals("一段纯文字", captor.getValue().getContent());
        // 类型必须落库（share.type 非空约束）：曾因发布时漏设 type 导致所有发布都报 500
        assertEquals(Share.TYPE_TEXT, captor.getValue().getType());
        assertEquals(7L, captor.getValue().getUserId());
        assertEquals(Share.STATUS_NORMAL, captor.getValue().getStatus());
    }

    @Test
    void linkShareStoresTypeAndTrimmedFields() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(anyLong())).thenReturn(row(1, 7, Share.STATUS_NORMAL));
        org.mockito.Mockito.doAnswer(inv -> {
            ((Share) inv.getArgument(0)).setId(1L);
            return null;
        }).when(shareMapper).insertShare(any());

        service.publish(linkDto("  https://example.com/a  ", "  很好用  "));

        ArgumentCaptor<Share> captor = ArgumentCaptor.forClass(Share.class);
        verify(shareMapper).insertShare(captor.capture());
        assertEquals(Share.TYPE_LINK, captor.getValue().getType());
        assertEquals("https://example.com/a", captor.getValue().getUrl());
        assertEquals("很好用", captor.getValue().getContent());
    }

    @Test
    void textShareIsLimitedToTwoThousandCharacters() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));

        assertThrows(ShareException.class,
                () -> service.publish(new SharePublishDTO(Share.TYPE_TEXT, null, null, null, "字".repeat(2001), null)));
    }

    // ---------- 修改 / 删除权限 ----------

    @Test
    void onlyAuthorCanUpdate() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_NORMAL));

        assertThrows(ShareException.class, () -> service.update(5L, linkDto("https://example.com", "改")));
        verify(shareMapper, never()).updateShareContent(any());
    }

    @Test
    void authorCannotChangeTypeWhenUpdating() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 7, Share.STATUS_NORMAL));

        assertThrows(ShareException.class,
                () -> service.update(5L, new SharePublishDTO(Share.TYPE_TEXT, null, null, null, "x", null)));
    }

    @Test
    void deletedShareCannotBeUpdatedOrDeletedAgain() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 7, Share.STATUS_DELETED));

        assertThrows(ShareException.class, () -> service.update(5L, linkDto("https://example.com", "改")));
        assertThrows(ShareException.class, () -> service.delete(5L));
        verify(shareMapper, never()).softDelete(anyLong(), anyLong(), any());
    }

    @Test
    void authorCanDeleteOwnShare() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 7, Share.STATUS_NORMAL));

        service.delete(5L);

        verify(shareMapper).softDelete(eq(5L), eq(7L), any());
        // 删除分享时撤回相关通知
        verify(notificationService).onShareDeleted(5L);
    }

    @Test
    void ordinaryUserCannotDeleteOthersShareButAdminCan() {
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_NORMAL));

        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        assertThrows(InsufficientPermissionsException.class, () -> service.delete(5L));

        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_ADMIN, LocalDateTime.now().minusDays(1)));
        service.delete(5L);
        verify(shareMapper).softDelete(eq(5L), eq(7L), any());
    }

    @Test
    void restoreIsAdminOnly() {
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_DELETED));

        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        assertThrows(InsufficientPermissionsException.class, () -> service.restore(5L));

        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_ADMIN, LocalDateTime.now().minusDays(1)));
        service.restore(5L);
        verify(shareMapper).restore(5L);
    }

    // ---------- 搜索 ----------

    @Test
    void searchSplitsKeywordsAndMarksCurrentUserReactions() {
        List<String> patterns = List.of("%项目%", "%工具%");
        when(shareMapper.countSearch(patterns)).thenReturn(1L);
        when(shareMapper.selectSearchRows(eq(patterns), eq(0), eq(20))).thenReturn(List.of(row(5, 8, Share.STATUS_NORMAL)));
        when(reactionMapper.selectLikedShareIds(7L, List.of(5L))).thenReturn(List.of(5L));
        when(reactionMapper.selectFavoriteShareIds(7L, List.of(5L))).thenReturn(List.of());

        var page = service.search("  项目   工具  ", 1, 20);

        assertEquals(1L, page.total());
        assertEquals(1, page.list().size());
        assertTrue(page.list().get(0).getLiked());
        assertFalse(page.list().get(0).getFavorited());
    }

    @Test
    void searchEscapesLikeWildcards() {
        // % 和 _ 如果不转义，输入一个 % 就能匹配所有分享
        assertEquals(List.of("%100\\%%"), ShareServiceImpl.toLikePatterns("100%"));
        assertEquals(List.of("%a\\_b%"), ShareServiceImpl.toLikePatterns("a_b"));
        assertEquals(List.of("%a\\\\b%"), ShareServiceImpl.toLikePatterns("a\\b"));
    }

    @Test
    void searchRejectsEmptyKeywordAndCapsTheNumberOfTerms() {
        assertThrows(ShareException.class, () -> service.search("   ", 1, 20));
        assertThrows(ShareException.class, () -> service.search(null, 1, 20));
        assertEquals(List.of("%a%", "%b%", "%c%", "%d%", "%e%"), ShareServiceImpl.toLikePatterns("a b c d e f g"));
        verify(shareMapper, never()).countSearch(any());
    }

    @Test
    void searchRequiresLogin() {
        BaseContext.clearAll();
        assertThrows(InsufficientPermissionsException.class, () -> service.search("项目", 1, 20));
    }

    // ---------- 点赞 / 收藏 ----------

    @Test
    void repeatedLikeDoesNotInflateCount() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_NORMAL));
        // 第二次点赞：INSERT IGNORE 返回 0
        when(reactionMapper.insertLike(eq(5L), eq(7L), any())).thenReturn(0);
        when(reactionMapper.selectLikedShareIds(7L, List.of(5L))).thenReturn(List.of(5L));
        when(reactionMapper.countFavorite(5L, 7L)).thenReturn(0);

        ShareReactionVO state = service.toggleLike(5L, true);

        assertTrue(state.liked());
        verify(reactionMapper, never()).changeLikeCount(anyLong(), anyInt());
        // 重复点赞不会再通知作者一次
        verify(notificationService, never()).onLiked(any(), any(), any());
    }

    @Test
    void firstLikeIncrementsCountOnce() {
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_NORMAL));
        when(reactionMapper.insertLike(eq(5L), eq(7L), any())).thenReturn(1);

        service.toggleLike(5L, true);

        verify(reactionMapper).changeLikeCount(5L, 1);
        // 同时通知分享作者（8）
        verify(notificationService).onLiked(5L, 8L, 7L);
    }

    @Test
    void unlikeWithdrawsTheLikeNotification() {
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_NORMAL));
        when(reactionMapper.deleteLike(5L, 7L)).thenReturn(1);

        service.toggleLike(5L, false);

        verify(reactionMapper).changeLikeCount(5L, -1);
        verify(notificationService).onUnliked(5L, 7L);
    }

    @Test
    void unlikingWhenNeverLikedDoesNotTouchCount() {
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_NORMAL));
        when(reactionMapper.deleteLike(5L, 7L)).thenReturn(0);

        service.toggleLike(5L, false);

        verify(reactionMapper, never()).changeLikeCount(anyLong(), anyInt());
        // 从没赞过，也就没有通知可撤回
        verify(notificationService, never()).onUnliked(any(), any());
    }

    @Test
    void cannotLikeDeletedShare() {
        when(shareMapper.selectRowById(5L)).thenReturn(row(5, 8, Share.STATUS_DELETED));

        assertThrows(ShareException.class, () -> service.toggleLike(5L, true));
        assertThrows(ShareException.class, () -> service.toggleFavorite(5L, true));
        verify(reactionMapper, never()).insertLike(anyLong(), anyLong(), any());
        verify(reactionMapper, never()).insertFavorite(anyLong(), anyLong(), any());
    }

    @Test
    void feedMarksCurrentUserReactions() {
        when(shareMapper.countByStatus(1, null)).thenReturn(2L);
        ShareRow a = row(1, 8, Share.STATUS_NORMAL);
        ShareRow b = row(2, 9, Share.STATUS_NORMAL);
        when(shareMapper.selectRows(1, null, 0, 20)).thenReturn(List.of(a, b));
        when(reactionMapper.selectLikedShareIds(7L, List.of(1L, 2L))).thenReturn(List.of(1L));
        when(reactionMapper.selectFavoriteShareIds(7L, List.of(1L, 2L))).thenReturn(List.of(2L));

        var page = service.feed(1, 20);

        assertEquals(2, page.total());
        assertFalse(page.hasMore());
        assertTrue(page.list().get(0).getLiked());
        assertFalse(page.list().get(0).getFavorited());
        assertFalse(page.list().get(1).getLiked());
        assertTrue(page.list().get(1).getFavorited());
    }

    @Test
    void pageSizeIsCappedAtFifty() {
        when(shareMapper.countByStatus(1, null)).thenReturn(0L);

        var page = service.feed(0, 9999);

        assertEquals(1, page.page());
        assertEquals(50, page.size());
        verify(shareMapper).selectRows(1, null, 0, 50);
    }

    @Test
    void unknownUserHasNoShares() {
        when(userMapper.selectUserById(99L)).thenReturn(null);

        assertThrows(com.createpen.fifteenhundun.common.exception.MyException.UserNotFoundException.class,
                () -> service.byUser(99L, 1, 20));
    }

    @Test
    void unauthenticatedRequestIsRejected() {
        BaseContext.clearAll();

        assertThrows(InsufficientPermissionsException.class, () -> service.feed(1, 20));
        verify(shareMapper, never()).selectRows(anyInt(), isNull(), anyInt(), anyInt());
    }

    // ---------- 图片 / 视频 ----------

    @Test
    void textShareWithMediaAllowsEmptyContentAndBindsMedia() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        ShareMedia img = media(1L, 7L, "a".repeat(32), null, ShareMedia.TYPE_IMAGE);
        when(mediaService.resolveNewMedia(7L, List.of(img.getToken()))).thenReturn(List.of(img));
        org.mockito.Mockito.doAnswer(inv -> {
            ((Share) inv.getArgument(0)).setId(100L);
            return null;
        }).when(shareMapper).insertShare(any());
        when(shareMapper.selectRowById(100L)).thenReturn(row(100, 7, Share.STATUS_NORMAL));
        when(mediaService.listByShare(100L)).thenReturn(List.of(mediaVO(img.getToken(), ShareMedia.TYPE_IMAGE)));

        var vo = service.publish(new SharePublishDTO(Share.TYPE_TEXT, null, null, null, null, List.of(img.getToken())));

        assertEquals(100L, vo.getId());
        assertEquals(1, vo.getMedia().size());
        ArgumentCaptor<Share> captor = ArgumentCaptor.forClass(Share.class);
        verify(shareMapper).insertShare(captor.capture());
        assertNull(captor.getValue().getContent());
        verify(mediaService).bindNew(100L, 7L, List.of(img));
    }

    @Test
    void textShareWithoutMediaStillNeedsContent() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));

        assertThrows(ShareException.class,
                () -> service.publish(new SharePublishDTO(Share.TYPE_TEXT, null, null, null, null, null)));
        assertThrows(ShareException.class,
                () -> service.publish(new SharePublishDTO(Share.TYPE_TEXT, null, null, null, "  ", List.of())));
        verify(shareMapper, never()).insertShare(any());
    }

    @Test
    void linkShareWithMediaStillNeedsComment() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        ShareMedia img = media(1L, 7L, "b".repeat(32), null, ShareMedia.TYPE_IMAGE);
        when(mediaService.resolveNewMedia(7L, List.of(img.getToken()))).thenReturn(List.of(img));

        assertThrows(ShareException.class, () -> service.publish(
                new SharePublishDTO(Share.TYPE_LINK, "https://example.com", null, null, "   ", List.of(img.getToken()))));
        verify(shareMapper, never()).insertShare(any());
    }

    @Test
    void editCanRemoveMediaWhenTextStillExists() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        ShareRow existing = row(5, 7, Share.STATUS_NORMAL);
        existing.setType(Share.TYPE_TEXT);
        when(shareMapper.selectRowById(5L)).thenReturn(existing);
        when(mediaService.listEntities(5L))
                .thenReturn(List.of(media(1L, 7L, "c".repeat(32), 5L, ShareMedia.TYPE_IMAGE)));
        when(mediaService.listByShare(5L)).thenReturn(List.of());

        service.update(5L, new SharePublishDTO(Share.TYPE_TEXT, null, null, null, "只剩文字", List.of()));

        verify(mediaService).sync(5L, 7L, List.of());
        verify(shareMapper).updateShareContent(any());
    }

    @Test
    void removingLastMediaNeedsTextBeforeSync() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        ShareRow existing = row(5, 7, Share.STATUS_NORMAL);
        existing.setType(Share.TYPE_TEXT);
        when(shareMapper.selectRowById(5L)).thenReturn(existing);
        when(mediaService.listEntities(5L))
                .thenReturn(List.of(media(1L, 7L, "d".repeat(32), 5L, ShareMedia.TYPE_IMAGE)));

        assertThrows(ShareException.class, () -> service.update(5L,
                new SharePublishDTO(Share.TYPE_TEXT, null, null, null, "  ", List.of())));

        verify(mediaService, never()).sync(any(), any(), any());
        verify(shareMapper, never()).updateShareContent(any());
    }

    @Test
    void editWithoutMediaTokensKeepsExistingMedia() {
        when(userMapper.selectUserById(7L)).thenReturn(user(7, STATUS_USER, LocalDateTime.now().minusDays(1)));
        ShareRow existing = row(5, 7, Share.STATUS_NORMAL);
        existing.setType(Share.TYPE_TEXT);
        when(shareMapper.selectRowById(5L)).thenReturn(existing);
        ShareMedia img = media(1L, 7L, "e".repeat(32), 5L, ShareMedia.TYPE_IMAGE);
        when(mediaService.listEntities(5L)).thenReturn(List.of(img));
        when(mediaService.listByShare(5L)).thenReturn(List.of(mediaVO(img.getToken(), ShareMedia.TYPE_IMAGE)));

        var vo = service.update(5L, new SharePublishDTO(Share.TYPE_TEXT, null, null, null, null, null));

        assertEquals(1, vo.getMedia().size());
        verify(mediaService).sync(5L, 7L, null);
    }

    @Test
    void feedAttachesMediaByShare() {
        when(shareMapper.countByStatus(1, null)).thenReturn(2L);
        ShareRow a = row(1, 8, Share.STATUS_NORMAL);
        ShareRow b = row(2, 9, Share.STATUS_NORMAL);
        when(shareMapper.selectRows(1, null, 0, 20)).thenReturn(List.of(a, b));
        when(reactionMapper.selectLikedShareIds(7L, List.of(1L, 2L))).thenReturn(List.of());
        when(reactionMapper.selectFavoriteShareIds(7L, List.of(1L, 2L))).thenReturn(List.of());
        when(mediaService.mapByShares(List.of(1L, 2L)))
                .thenReturn(Map.of(1L, List.of(mediaVO("f".repeat(32), ShareMedia.TYPE_IMAGE))));

        var page = service.feed(1, 20);

        assertEquals(1, page.list().get(0).getMedia().size());
        assertTrue(page.list().get(1).getMedia().isEmpty());
    }
}
