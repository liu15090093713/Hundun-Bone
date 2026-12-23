package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.ShareException;
import com.createpen.fifteenhundun.module.share.mapper.ShareMediaMapper;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareMedia;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareMediaVO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * 分享图片/视频：按内容识别格式、数量与大小限制、归属校验、发布绑定、编辑同步、过期清理
 */
class ShareMediaServiceImplTest {

    @TempDir
    Path tempDir;

    private final ShareMediaMapper mapper = mock(ShareMediaMapper.class);
    private ShareMediaServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new ShareMediaServiceImpl(mapper, tempDir.toString());
        BaseContext.setCurrentId(7L);
        BaseContext.setCurrentUsername("alice");
    }

    @AfterEach
    void tearDown() {
        BaseContext.clearAll();
    }

    private static byte[] png(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(image, "png", out));
        return out.toByteArray();
    }

    private static byte[] mp4() {
        byte[] bytes = new byte[64];
        bytes[0] = 0;
        bytes[1] = 0;
        bytes[2] = 0;
        bytes[3] = 24;
        bytes[4] = 'f';
        bytes[5] = 't';
        bytes[6] = 'y';
        bytes[7] = 'p';
        bytes[8] = 'i';
        bytes[9] = 's';
        bytes[10] = 'o';
        bytes[11] = 'm';
        return bytes;
    }

    private static byte[] webm() {
        byte[] head = {0x1A, 0x45, (byte) 0xDF, (byte) 0xA3};
        byte[] rest = "....webm....".getBytes(StandardCharsets.ISO_8859_1);
        byte[] bytes = new byte[head.length + rest.length];
        System.arraycopy(head, 0, bytes, 0, head.length);
        System.arraycopy(rest, 0, bytes, head.length, rest.length);
        return bytes;
    }

    private static ShareMedia media(long id, long userId, String token, Long shareId, int type) {
        ShareMedia m = new ShareMedia();
        m.setId(id);
        m.setUserId(userId);
        m.setToken(token);
        m.setShareId(shareId);
        m.setType(type);
        m.setSortOrder(0);
        return m;
    }

    // ---------- 上传 ----------

    @Test
    void uploadPngStoresOriginalBytesAndMetadata() throws Exception {
        byte[] raw = png(12, 8);
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", raw);
        doAnswer(inv -> {
            ((ShareMedia) inv.getArgument(0)).setId(1L);
            return 1;
        }).when(mapper).insert(any());

        ShareMediaVO vo = service.upload(file, ShareMedia.TYPE_IMAGE);

        assertEquals(ShareMedia.TYPE_IMAGE, vo.getType());
        assertEquals("image/png", vo.getContentType());
        assertEquals(12, vo.getWidth());
        assertEquals(8, vo.getHeight());
        assertEquals((long) raw.length, vo.getSize());
        assertEquals("/api/media/" + vo.getToken(), vo.getUrl());
        assertTrue(vo.getToken().matches("[0-9a-f]{32}"));
        assertArrayEquals(raw, Files.readAllBytes(tempDir.resolve(vo.getToken())));
    }

    @Test
    void uploadRejectsDisguisedImage() {
        MockMultipartFile fake = new MockMultipartFile("file", "evil.png", "image/png", "not an image".getBytes());

        assertThrows(IllegalArgumentException.class, () -> service.upload(fake, ShareMedia.TYPE_IMAGE));
        verify(mapper, never()).insert(any());
    }

    @Test
    void uploadAcceptsMp4AndWebm() {
        MockMultipartFile mp4 = new MockMultipartFile("file", "a.mp4", "video/mp4", mp4());
        MockMultipartFile webm = new MockMultipartFile("file", "a.webm", "video/webm", webm());
        doAnswer(inv -> 1).when(mapper).insert(any());

        assertEquals("video/mp4", service.upload(mp4, ShareMedia.TYPE_VIDEO).getContentType());
        assertEquals("video/webm", service.upload(webm, ShareMedia.TYPE_VIDEO).getContentType());
    }

    @Test
    void uploadRejectsMovWithConvertHint() {
        byte[] mov = mp4();
        mov[8] = 'q';
        mov[9] = 't';
        mov[10] = ' ';
        mov[11] = ' ';
        MockMultipartFile file = new MockMultipartFile("file", "a.mov", "video/quicktime", mov);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.upload(file, ShareMedia.TYPE_VIDEO));
        assertTrue(e.getMessage().contains("MOV"));
        verify(mapper, never()).insert(any());
    }

    @Test
    void uploadRejectsOversizedImage() {
        MockMultipartFile file = mock(MockMultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getSize()).thenReturn(ShareMediaServiceImpl.MAX_IMAGE_BYTES + 1);

        assertThrows(IllegalArgumentException.class, () -> service.upload(file, ShareMedia.TYPE_IMAGE));
    }

    @Test
    void insertFailureRemovesWrittenFile() throws Exception {
        byte[] raw = png(4, 4);
        MockMultipartFile file = new MockMultipartFile("file", "a.png", "image/png", raw);
        when(mapper.insert(any())).thenThrow(new RuntimeException("db down"));

        assertThrows(RuntimeException.class, () -> service.upload(file, ShareMedia.TYPE_IMAGE));
        try (var files = Files.list(tempDir)) {
            assertEquals(0, files.count(), "数据库写入失败后磁盘不应留下文件");
        }
    }

    // ---------- 归属与删除 ----------

    @Test
    void cannotRemoveOthersUpload() {
        ShareMedia m = media(1L, 8L, "a".repeat(32), null, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByToken(m.getToken())).thenReturn(m);

        assertThrows(ShareException.class, () -> service.removeUnbound(m.getToken()));
        verify(mapper, never()).deleteUnboundById(anyLong());
    }

    @Test
    void removeUnboundDeletesRecordAndFile() throws Exception {
        String token = "b".repeat(32);
        Path file = tempDir.resolve(token);
        Files.writeString(file, "x");
        ShareMedia m = media(1L, 7L, token, null, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByToken(token)).thenReturn(m);
        when(mapper.deleteUnboundById(1L)).thenReturn(1);

        service.removeUnbound(token);

        assertFalse(Files.exists(file));
    }

    @Test
    void boundMediaCannotBeRemovedAsUnbound() {
        String token = "c".repeat(32);
        ShareMedia m = media(1L, 7L, token, 5L, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByToken(token)).thenReturn(m);

        assertThrows(ShareException.class, () -> service.removeUnbound(token));
    }

    // ---------- 组合与绑定 ----------

    @Test
    void compositionRules() {
        List<ShareMedia> nine = new ArrayList<>();
        for (int i = 0; i < 9; i++) {
            nine.add(media(i + 1, 7, "a".repeat(32), null, ShareMedia.TYPE_IMAGE));
        }
        assertDoesNotThrow(() -> ShareMediaServiceImpl.validateComposition(nine));

        nine.add(media(10, 7, "a".repeat(32), null, ShareMedia.TYPE_IMAGE));
        assertThrows(ShareException.class, () -> ShareMediaServiceImpl.validateComposition(nine));

        List<ShareMedia> mixed = List.of(
                media(1, 7, "a".repeat(32), null, ShareMedia.TYPE_IMAGE),
                media(2, 7, "b".repeat(32), null, ShareMedia.TYPE_VIDEO));
        assertThrows(ShareException.class, () -> ShareMediaServiceImpl.validateComposition(mixed));

        List<ShareMedia> twoVideos = List.of(
                media(1, 7, "a".repeat(32), null, ShareMedia.TYPE_VIDEO),
                media(2, 7, "b".repeat(32), null, ShareMedia.TYPE_VIDEO));
        assertThrows(ShareException.class, () -> ShareMediaServiceImpl.validateComposition(twoVideos));
    }

    @Test
    void resolveNewMediaKeepsOrderAndRejectsForeignOrUsedMedia() {
        String t1 = "1".repeat(32);
        String t2 = "2".repeat(32);
        ShareMedia a = media(1L, 7L, t1, null, ShareMedia.TYPE_IMAGE);
        ShareMedia b = media(2L, 7L, t2, null, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByTokens(List.of(t2, t1))).thenReturn(List.of(a, b));

        List<ShareMedia> resolved = service.resolveNewMedia(7L, List.of(" " + t2 + " ", t1));
        assertEquals(List.of(b, a), resolved);

        ShareMedia foreign = media(3L, 8L, "3".repeat(32), null, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByTokens(List.of(foreign.getToken()))).thenReturn(List.of(foreign));
        assertThrows(ShareException.class, () -> service.resolveNewMedia(7L, List.of(foreign.getToken())));

        ShareMedia used = media(4L, 7L, "4".repeat(32), 9L, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByTokens(List.of(used.getToken()))).thenReturn(List.of(used));
        assertThrows(ShareException.class, () -> service.resolveNewMedia(7L, List.of(used.getToken())));

        assertThrows(ShareException.class, () -> service.resolveNewMedia(7L, List.of(t1, t1)));
    }

    @Test
    void bindNewAssignsShareAndOrder() {
        ShareMedia a = media(1L, 7L, "a".repeat(32), null, ShareMedia.TYPE_IMAGE);
        ShareMedia b = media(2L, 7L, "b".repeat(32), null, ShareMedia.TYPE_IMAGE);
        when(mapper.bindNew(1L, 100L, 7L, 0)).thenReturn(1);
        when(mapper.bindNew(2L, 100L, 7L, 1)).thenReturn(1);

        service.bindNew(100L, 7L, List.of(a, b));

        assertEquals(100L, a.getShareId());
        assertEquals(0, a.getSortOrder());
        assertEquals(1, b.getSortOrder());
    }

    // ---------- 编辑同步 / 清理 ----------

    @Test
    void syncRemovesDroppedMediaAndItsFile() throws Exception {
        String keepToken = "a".repeat(32);
        String dropToken = "b".repeat(32);
        Path dropFile = tempDir.resolve(dropToken);
        Files.writeString(dropFile, "x");
        ShareMedia keep = media(1L, 7L, keepToken, 5L, ShareMedia.TYPE_IMAGE);
        ShareMedia drop = media(2L, 7L, dropToken, 5L, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByShareId(5L)).thenReturn(List.of(keep, drop));
        when(mapper.deleteById(2L)).thenReturn(1);

        List<ShareMedia> result = service.sync(5L, 7L, List.of(keepToken));

        assertEquals(List.of(keep), result);
        verify(mapper).deleteById(2L);
        assertFalse(Files.exists(dropFile));
    }

    @Test
    void syncRejectsTokenBelongingToSomeoneElse() {
        String token = "c".repeat(32);
        ShareMedia foreign = media(3L, 8L, token, null, ShareMedia.TYPE_IMAGE);
        when(mapper.selectByShareId(5L)).thenReturn(List.of());
        when(mapper.selectByTokens(List.of(token))).thenReturn(List.of(foreign));

        assertThrows(ShareException.class, () -> service.sync(5L, 7L, List.of(token)));
        verify(mapper, never()).deleteById(anyLong());
    }

    @Test
    void cleanupDeletesOnlyExpiredUnboundMedia() throws Exception {
        String t1 = "a".repeat(32);
        String t2 = "b".repeat(32);
        Path f1 = tempDir.resolve(t1);
        Path f2 = tempDir.resolve(t2);
        Files.writeString(f1, "x");
        Files.writeString(f2, "y");
        ShareMedia m1 = media(1L, 7L, t1, null, ShareMedia.TYPE_IMAGE);
        ShareMedia m2 = media(2L, 7L, t2, null, ShareMedia.TYPE_IMAGE);
        when(mapper.selectExpiredUnbound(any(LocalDateTime.class))).thenReturn(List.of(m1, m2));
        // 第二条在删除前刚好被发布绑定，删除条件不成立
        when(mapper.deleteUnboundById(1L)).thenReturn(1);
        when(mapper.deleteUnboundById(2L)).thenReturn(0);

        int count = service.cleanupExpired();

        assertEquals(1, count);
        assertFalse(Files.exists(f1));
        assertTrue(Files.exists(f2));
    }

    @Test
    void loadReturnsFileAndHandlesBadToken() throws Exception {
        String token = "d".repeat(32);
        ShareMedia m = media(1L, 7L, token, 5L, ShareMedia.TYPE_IMAGE);
        m.setContentType("image/png");
        when(mapper.selectByToken(token)).thenReturn(m);
        Path file = tempDir.resolve(token);
        Files.writeString(file, "hello");

        var loaded = service.load(token);
        assertNotNull(loaded);
        assertEquals(5L, loaded.size());
        assertEquals("image/png", loaded.contentType());
        assertNull(service.load("not-a-token"));
        assertNull(service.load("e".repeat(32)));
    }

    @Test
    void tokenFormatAndImageContentTypes() {
        assertTrue(ShareMediaServiceImpl.isValidToken(ShareMediaServiceImpl.newToken()));
        assertFalse(ShareMediaServiceImpl.isValidToken("../etc/passwd"));
        assertFalse(ShareMediaServiceImpl.isValidToken(null));
        assertEquals("image/jpeg", ShareMediaServiceImpl.imageContentType("JPEG"));
        assertEquals("image/webp", ShareMediaServiceImpl.imageContentType("webp"));
        assertEquals("image/gif", ShareMediaServiceImpl.imageContentType("gif"));
        assertNull(ShareMediaServiceImpl.imageContentType("tiff"));
    }
}
