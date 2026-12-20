package com.createpen.fifteenhundun.module.user.service.serviceimpl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.module.user.cache.UserRedisService;
import com.createpen.fifteenhundun.module.user.mapper.UserAvatarMapper;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.user.pojo.Entity.UserAvatar;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 头像处理：裁剪、缩放、格式判断，以及上传与恢复默认
 */
class AvatarServiceImplTest {

    private final UserAvatarMapper avatarMapper = mock(UserAvatarMapper.class);
    private final UserMapper userMapper = mock(UserMapper.class);
    private final UserRedisService userRedisService = mock(UserRedisService.class);
    private final AvatarServiceImpl service = new AvatarServiceImpl(avatarMapper, userMapper, userRedisService);

    @BeforeEach
    void login() {
        BaseContext.setCurrentId(7L);
    }

    @AfterEach
    void logout() {
        BaseContext.clearAll();
    }

    private static byte[] image(String format, int width, int height, boolean transparent) throws IOException {
        BufferedImage img = new BufferedImage(width, height,
                transparent ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(transparent ? new Color(0, 0, 0, 0) : Color.WHITE);
        g.fillRect(0, 0, width, height);
        g.setColor(new Color(195, 39, 43));
        g.fillRect(width / 4, height / 4, width / 2, height / 2);
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(img, format, out), "测试图片写入失败: " + format);
        return out.toByteArray();
    }

    private static MockMultipartFile file(byte[] bytes, String name) {
        return new MockMultipartFile("file", name, "application/octet-stream", bytes);
    }

    // ---------- 上传 ----------

    @Test
    void uploadSavesSquareJpegAndUpdatesTheProfile() throws Exception {
        byte[] jpg = image("jpeg", 800, 400, false);
        when(avatarMapper.upsert(any())).thenReturn(1);

        String url = service.upload(file(jpg, "photo.jpg"));

        ArgumentCaptor<UserAvatar> captor = ArgumentCaptor.forClass(UserAvatar.class);
        verify(avatarMapper).upsert(captor.capture());
        UserAvatar saved = captor.getValue();

        assertEquals(7L, saved.getUserId());
        assertEquals("image/jpeg", saved.getContentType());
        assertEquals(32, saved.getToken().length());
        assertTrue(saved.getToken().matches("[0-9a-f]{32}"));
        assertEquals("/api/avatar/" + saved.getToken(), url);
        assertNotNull(saved.getUpdatedAt());

        // 存进去的是 256×256 的 JPEG，不是原图
        BufferedImage stored = ImageIO.read(new ByteArrayInputStream(saved.getData()));
        assertEquals(256, stored.getWidth());
        assertEquals(256, stored.getHeight());
        assertEquals("jpeg", ImageIO.getImageReaders(
                ImageIO.createImageInputStream(new ByteArrayInputStream(saved.getData()))).next().getFormatName().toLowerCase());

        verify(userMapper).updateUserAvatarPathById(7L, url);
        // 资料缓存要清掉，否则页面上还是旧头像
        verify(userRedisService).clearUserdata(7L);
    }

    @Test
    void pngWithTransparencyIsFlattenedOntoWhite() throws Exception {
        byte[] png = image("png", 300, 300, true);
        when(avatarMapper.upsert(any())).thenReturn(1);

        service.upload(file(png, "logo.png"));

        ArgumentCaptor<UserAvatar> captor = ArgumentCaptor.forClass(UserAvatar.class);
        verify(avatarMapper).upsert(captor.capture());
        BufferedImage stored = ImageIO.read(new ByteArrayInputStream(captor.getValue().getData()));
        // 左上角原本是全透明，转成 JPEG 后应是白色而不是黑色
        Color corner = new Color(stored.getRGB(1, 1));
        assertTrue(corner.getRed() > 240 && corner.getGreen() > 240 && corner.getBlue() > 240,
                "透明区域应变成白色，实际是 " + corner);
    }

    @Test
    void uploadRejectsFilesThatAreNotImages() {
        byte[] notImage = "这不是图片".getBytes();
        var error = assertThrows(IllegalArgumentException.class, () -> service.upload(file(notImage, "a.jpg")));
        assertTrue(error.getMessage().contains("无法识别"));
        verify(avatarMapper, never()).upsert(any());
    }

    @Test
    void uploadRejectsEmptyAndOversizedFiles() {
        assertThrows(IllegalArgumentException.class, () -> service.upload(file(new byte[0], "empty.jpg")));
        assertThrows(IllegalArgumentException.class, () -> service.upload(null));

        byte[] tooBig = new byte[(int) AvatarServiceImpl.MAX_UPLOAD_BYTES + 1];
        var error = assertThrows(IllegalArgumentException.class, () -> service.upload(file(tooBig, "big.jpg")));
        assertTrue(error.getMessage().contains("5MB"));
        verify(avatarMapper, never()).upsert(any());
    }

    @Test
    void uploadRejectsHugePixelCountEvenWhenFileIsSmall() throws Exception {
        // 一张 6000×6000 的纯色 PNG 只有一百多 KB，但解开后是 3600 万像素、约 144MB 内存
        byte[] wide = image("png", 6000, 6000, false);
        assertTrue(wide.length < AvatarServiceImpl.MAX_UPLOAD_BYTES, "这张测试图片应当小于 5MB，实际 " + wide.length);
        assertTrue(6000L * 6000L > AvatarServiceImpl.MAX_PIXELS);

        var error = assertThrows(IllegalArgumentException.class, () -> service.upload(file(wide, "wide.png")));
        assertTrue(error.getMessage().contains("尺寸太大"), error.getMessage());
    }

    @Test
    void uploadRequiresLogin() {
        BaseContext.clearAll();
        assertThrows(InsufficientPermissionsException.class, () -> service.upload(file(new byte[10], "a.jpg")));
    }

    @Test
    void replacingTheAvatarGivesANewAddress() throws Exception {
        byte[] jpg = image("jpeg", 300, 300, false);
        when(avatarMapper.upsert(any())).thenReturn(1);

        String first = service.upload(file(jpg, "a.jpg"));
        String second = service.upload(file(jpg, "b.jpg"));

        assertNotEquals(first, second, "换头像后地址必须变，浏览器才不会拿到旧图");
    }

    // ---------- 恢复默认 ----------

    @Test
    void resetDeletesTheImageAndClearsTheProfileField() {
        service.reset();

        verify(avatarMapper).deleteByUserId(7L);
        verify(userMapper).updateUserAvatarPathById(7L, "");
        verify(userRedisService).clearUserdata(7L);
    }

    // ---------- 读取 ----------

    @Test
    void findByTokenOnlyAcceptsWellFormedTokens() {
        when(avatarMapper.selectByToken(anyString())).thenReturn(new UserAvatar());

        assertNotNull(service.findByToken("0123456789abcdef0123456789abcdef"));
        assertNull(service.findByToken(null));
        assertNull(service.findByToken("short"));
        assertNull(service.findByToken("0123456789abcdef0123456789abcdef0"));
        verify(avatarMapper, never()).selectByToken("short");
    }

    @Test
    void findByTokenReturnsNullWhenNothingStored() {
        when(avatarMapper.selectByToken("0123456789abcdef0123456789abcdef")).thenReturn(null);
        assertNull(service.findByToken("0123456789abcdef0123456789abcdef"));
    }

    // ---------- 图片处理 ----------

    @Test
    void centerSquareCropsTheLongerSide() throws Exception {
        BufferedImage wide = ImageIO.read(new ByteArrayInputStream(image("png", 400, 200, false)));
        BufferedImage square = AvatarServiceImpl.centerSquare(wide);
        assertEquals(200, square.getWidth());
        assertEquals(200, square.getHeight());

        BufferedImage tall = ImageIO.read(new ByteArrayInputStream(image("png", 200, 500, false)));
        BufferedImage tallSquare = AvatarServiceImpl.centerSquare(tall);
        assertEquals(200, tallSquare.getWidth());
        assertEquals(200, tallSquare.getHeight());
    }

    @Test
    void smallImagesAreEnlargedToTheSameSize() throws Exception {
        BufferedImage tiny = ImageIO.read(new ByteArrayInputStream(image("png", 40, 40, false)));
        BufferedImage scaled = AvatarServiceImpl.scale(AvatarServiceImpl.centerSquare(tiny));
        assertEquals(AvatarServiceImpl.SIZE, scaled.getWidth());
        assertEquals(AvatarServiceImpl.SIZE, scaled.getHeight());
    }

    @Test
    void newTokenIsRandomAndUnique() {
        String a = AvatarServiceImpl.newToken();
        String b = AvatarServiceImpl.newToken();
        assertEquals(32, a.length());
        assertNotEquals(a, b);
    }
}
