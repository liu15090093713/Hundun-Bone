package com.createpen.fifteenhundun.module.user.service.serviceimpl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.module.user.cache.UserRedisService;
import com.createpen.fifteenhundun.module.user.mapper.UserAvatarMapper;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import com.createpen.fifteenhundun.module.user.pojo.Entity.UserAvatar;
import com.createpen.fifteenhundun.module.user.service.AvatarService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Iterator;

/**
 * 头像：把用户选的图片裁成正方形、缩小到 256×256，存成 JPEG 放进数据库。
 * <p>
 * 判断格式看的是图片内容本身，不看文件名或浏览器声明的类型——改个后缀名骗不过去。
 */
@Slf4j
@Service
public class AvatarServiceImpl implements AvatarService {

    /** 原图大小上限 */
    static final long MAX_UPLOAD_BYTES = 5L * 1024 * 1024;
    /** 保存的头像边长 */
    static final int SIZE = 256;
    /** 原图像素上限，挡住"小文件、巨大尺寸"的图片（解压后一张 2500 万像素的图约占 100MB 内存） */
    static final long MAX_PIXELS = 25_000_000L;
    /** 地址前缀：与接口路径一致，前端拿到就能直接放进 img */
    static final String URL_PREFIX = "/api/avatar/";
    private static final String CONTENT_TYPE = "image/jpeg";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAvatarMapper avatarMapper;
    private final UserMapper userMapper;
    private final UserRedisService userRedisService;

    public AvatarServiceImpl(UserAvatarMapper avatarMapper, UserMapper userMapper, UserRedisService userRedisService) {
        this.avatarMapper = avatarMapper;
        this.userMapper = userMapper;
        this.userRedisService = userRedisService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public String upload(MultipartFile file) {
        Long userId = currentUserId();
        byte[] processed = process(file);

        UserAvatar avatar = new UserAvatar();
        avatar.setUserId(userId);
        avatar.setToken(newToken());
        avatar.setContentType(CONTENT_TYPE);
        avatar.setData(processed);
        avatar.setUpdatedAt(LocalDateTime.now());
        avatarMapper.upsert(avatar);

        String url = URL_PREFIX + avatar.getToken();
        userMapper.updateUserAvatarPathById(userId, url);
        // 用户资料有缓存，改完要清掉，否则页面上的头像还是旧的
        userRedisService.clearUserdata(userId);
        log.info("用户 {} 更新了头像，大小 {} 字节", userId, processed.length);
        return url;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void reset() {
        Long userId = currentUserId();
        avatarMapper.deleteByUserId(userId);
        // 置空头像地址：UserMapper 里 updateUserAvatarPathById 传空串即可
        userMapper.updateUserAvatarPathById(userId, "");
        userRedisService.clearUserdata(userId);
        log.info("用户 {} 恢复了默认头像", userId);
    }

    @Override
    public UserAvatar findByToken(String token) {
        if (token == null || token.length() != 32) {
            return null;
        }
        return avatarMapper.selectByToken(token);
    }

    // ---------- 图片处理 ----------

    /** 校验并处理图片：读得出来、尺寸合理，然后裁成正方形并缩小 */
    byte[] process(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("请选择一张图片");
        }
        if (file.getSize() > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("图片不能超过 5MB");
        }
        byte[] raw;
        try {
            raw = file.getBytes();
        } catch (IOException e) {
            throw new IllegalArgumentException("图片读取失败，请重试");
        }
        BufferedImage source = decode(raw);
        BufferedImage square = centerSquare(source);
        BufferedImage scaled = scale(square);
        return toJpeg(scaled);
    }

    /**
     * 按内容解码。先只看文件头得到尺寸，超出上限就不解压整张图。
     * 支持 JPG、PNG、GIF、BMP 以及 WebP（WebP 由 imageio-webp 提供）
     */
    static BufferedImage decode(byte[] raw) {
        try (InputStream in = new ByteArrayInputStream(raw);
             ImageInputStream stream = ImageIO.createImageInputStream(in)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (readers == null || !readers.hasNext()) {
                throw new IllegalArgumentException("无法识别这张图片，请换一张 JPG、PNG 或 WebP");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new IllegalArgumentException("无法识别这张图片，请换一张 JPG、PNG 或 WebP");
                }
                if (width * height > MAX_PIXELS) {
                    throw new IllegalArgumentException("图片尺寸太大，请换一张小一点的");
                }
                BufferedImage image = reader.read(0);
                if (image == null) {
                    throw new IllegalArgumentException("无法识别这张图片，请换一张 JPG、PNG 或 WebP");
                }
                return image;
            } finally {
                reader.dispose();
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("头像解码失败: {}", e.getMessage());
            throw new IllegalArgumentException("无法识别这张图片，请换一张 JPG、PNG 或 WebP");
        }
    }

    /** 取正中间的正方形（横图切掉左右，竖图切掉上下） */
    static BufferedImage centerSquare(BufferedImage source) {
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;
        return source.getSubimage(x, y, side, side);
    }

    /** 缩小到 256×256；原图比这个小就放大，保证所有头像尺寸一致 */
    static BufferedImage scale(BufferedImage square) {
        BufferedImage target = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            // 透明 PNG 转成 JPEG 会变黑，先铺白底
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, SIZE, SIZE);
            g.drawImage(square, 0, 0, SIZE, SIZE, null);
        } finally {
            g.dispose();
        }
        return target;
    }

    static byte[] toJpeg(BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "jpeg", out)) {
                throw new IllegalArgumentException("图片处理失败，请换一张试试");
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalArgumentException("图片处理失败，请换一张试试");
        }
    }

    /** 32 位随机十六进制，猜不到 */
    static String newToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private static Long currentUserId() {
        Long id = BaseContext.getCurrentId();
        if (id == null || id <= 0) {
            throw new InsufficientPermissionsException("未登录或登录已过期");
        }
        return id;
    }
}
