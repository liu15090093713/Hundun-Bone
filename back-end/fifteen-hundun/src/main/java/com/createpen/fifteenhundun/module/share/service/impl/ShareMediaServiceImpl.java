package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.common.exception.MyException.ShareException;
import com.createpen.fifteenhundun.module.share.mapper.ShareMediaMapper;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareMedia;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareMediaVO;
import com.createpen.fifteenhundun.module.share.service.ShareMediaService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 分享媒体：图片与视频原样存到本地磁盘（不重编码，保留 GIF 动画），
 * 数据库里只记 token、归属与元数据。
 * <p>
 * 格式按文件内容判断，不看扩展名或浏览器声明的类型；图片只读文件头拿尺寸，
 * 不解压整张图，挡住“小文件、巨大尺寸”的图片。
 */
@Slf4j
@Service
public class ShareMediaServiceImpl implements ShareMediaService {

    /** 每条分享最多几张图片 */
    static final int MAX_IMAGES = 9;
    /** 每条分享最多几个视频 */
    static final int MAX_VIDEOS = 1;
    /** 单张图片大小上限 */
    static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    /** 单个视频大小上限 */
    static final long MAX_VIDEO_BYTES = 100L * 1024 * 1024;
    /** 图片像素上限（解压后一张 2500 万像素的图约占 100MB 内存） */
    static final long MAX_IMAGE_PIXELS = 25_000_000L;
    /** 未发布媒体保留多久，超过后由定时任务清理 */
    static final int UNBOUND_TTL_HOURS = 24;
    /** 访问地址前缀，与接口路径一致 */
    static final String URL_PREFIX = "/api/media/";

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Pattern TOKEN_PATTERN = Pattern.compile("[0-9a-f]{32}");
    private static final String IMAGE_HINT = "无法识别这张图片，请换一张 JPG、PNG、GIF、WebP 或 BMP";

    private final ShareMediaMapper mediaMapper;
    private final Path root;

    public ShareMediaServiceImpl(ShareMediaMapper mediaMapper,
                                 @Value("${fifteen-hundun.media.dir:uploads}") String mediaDir) {
        this.mediaMapper = mediaMapper;
        this.root = Path.of(mediaDir).toAbsolutePath().normalize();
    }

    // ---------- 上传 / 删除 ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareMediaVO upload(MultipartFile file, int type) {
        Long userId = currentUserId();
        if (type != ShareMedia.TYPE_IMAGE && type != ShareMedia.TYPE_VIDEO) {
            throw new IllegalArgumentException("媒体类型不合法");
        }
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(type == ShareMedia.TYPE_VIDEO ? "请选择要上传的视频" : "请选择要上传的图片");
        }
        ShareMedia media = new ShareMedia();
        media.setUserId(userId);
        media.setType(type);
        media.setToken(newToken());
        media.setSortOrder(0);
        media.setCreatedAt(LocalDateTime.now());
        Path target = filePath(media.getToken());

        if (type == ShareMedia.TYPE_IMAGE) {
            if (file.getSize() > MAX_IMAGE_BYTES) {
                throw new IllegalArgumentException("图片不能超过 10MB");
            }
            byte[] raw;
            try {
                raw = file.getBytes();
            } catch (IOException e) {
                throw new IllegalArgumentException("图片读取失败，请重试");
            }
            ImageInfo info = inspectImage(raw);
            ensureDir();
            try {
                Files.write(target, raw, StandardOpenOption.CREATE_NEW);
            } catch (IOException e) {
                throw new IllegalArgumentException("图片保存失败，请重试");
            }
            media.setContentType(info.contentType());
            media.setWidth(info.width());
            media.setHeight(info.height());
            media.setFileSize((long) raw.length);
        } else {
            if (file.getSize() > MAX_VIDEO_BYTES) {
                throw new IllegalArgumentException("视频不能超过 100MB");
            }
            VideoInfo info = inspectVideo(readHead(file, 64), file.getSize());
            ensureDir();
            try (InputStream in = file.getInputStream()) {
                // 不带 REPLACE_EXISTING：token 不会重复，目标已存在时直接报错而不是覆盖
                Files.copy(in, target);
            } catch (IOException e) {
                throw new IllegalArgumentException("视频保存失败，请重试");
            }
            media.setContentType(info.contentType());
            media.setFileSize(file.getSize());
        }

        try {
            mediaMapper.insert(media);
        } catch (RuntimeException e) {
            // 记录没写进去，把刚存的文件删掉，避免留下孤儿文件
            deleteFile(target);
            throw e;
        }
        log.info("用户 {} 上传了分享{}，{} 字节", userId, type == ShareMedia.TYPE_VIDEO ? "视频" : "图片", media.getFileSize());
        return toVO(media);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void removeUnbound(String token) {
        Long userId = currentUserId();
        if (!isValidToken(token)) {
            throw new ShareException("媒体不存在");
        }
        ShareMedia media = mediaMapper.selectByToken(token);
        if (media == null) {
            throw new ShareException("媒体不存在");
        }
        if (!Objects.equals(media.getUserId(), userId)) {
            throw new ShareException("只能删除自己上传的媒体");
        }
        if (media.getShareId() != null) {
            throw new ShareException("该媒体已发布，请到编辑中移除");
        }
        if (mediaMapper.deleteUnboundById(media.getId()) == 1) {
            deleteFile(filePath(token));
        }
    }

    @Override
    public MediaFile load(String token) {
        if (!isValidToken(token)) {
            return null;
        }
        ShareMedia media = mediaMapper.selectByToken(token);
        if (media == null) {
            return null;
        }
        Path path = filePath(token);
        if (!Files.isRegularFile(path)) {
            return null;
        }
        try {
            return new MediaFile(path, media.getContentType(), Files.size(path));
        } catch (IOException e) {
            return null;
        }
    }

    // ---------- 查询 ----------

    @Override
    public List<ShareMediaVO> listByShare(Long shareId) {
        if (shareId == null || shareId <= 0) {
            return List.of();
        }
        return toVOs(mediaMapper.selectByShareId(shareId));
    }

    @Override
    public Map<Long, List<ShareMediaVO>> mapByShares(List<Long> shareIds) {
        if (shareIds == null || shareIds.isEmpty()) {
            return Map.of();
        }
        List<ShareMedia> rows = mediaMapper.selectByShareIds(shareIds);
        if (rows == null || rows.isEmpty()) {
            return Map.of();
        }
        Map<Long, List<ShareMediaVO>> grouped = new LinkedHashMap<>();
        for (ShareMedia row : rows) {
            grouped.computeIfAbsent(row.getShareId(), k -> new ArrayList<>()).add(toVO(row));
        }
        return grouped;
    }

    @Override
    public List<ShareMedia> listEntities(Long shareId) {
        if (shareId == null || shareId <= 0) {
            return List.of();
        }
        List<ShareMedia> rows = mediaMapper.selectByShareId(shareId);
        return rows == null ? List.of() : rows;
    }

    // ---------- 发布 / 编辑时绑定 ----------

    @Override
    public List<ShareMedia> resolveNewMedia(Long userId, List<String> tokens) {
        List<String> cleaned = normalizeTokens(tokens);
        if (cleaned.isEmpty()) {
            return List.of();
        }
        if (new HashSet<>(cleaned).size() != cleaned.size()) {
            throw new ShareException("媒体不能重复添加");
        }
        for (String token : cleaned) {
            if (!isValidToken(token)) {
                throw new ShareException("部分媒体不存在或已失效，请重新上传");
            }
        }
        List<ShareMedia> rows = mediaMapper.selectByTokens(cleaned);
        if (rows == null || rows.size() != cleaned.size()) {
            throw new ShareException("部分媒体不存在或已失效，请重新上传");
        }
        Map<String, ShareMedia> byToken = new HashMap<>();
        for (ShareMedia row : rows) {
            byToken.put(row.getToken(), row);
        }
        List<ShareMedia> ordered = new ArrayList<>(cleaned.size());
        for (String token : cleaned) {
            ShareMedia row = byToken.get(token);
            if (row == null) {
                throw new ShareException("部分媒体不存在或已失效，请重新上传");
            }
            if (!Objects.equals(row.getUserId(), userId)) {
                throw new ShareException("只能使用自己上传的媒体");
            }
            if (row.getShareId() != null) {
                throw new ShareException("媒体已被使用，请重新上传");
            }
            ordered.add(row);
        }
        validateComposition(ordered);
        return ordered;
    }

    @Override
    public void bindNew(Long shareId, Long userId, List<ShareMedia> media) {
        if (media == null || media.isEmpty()) {
            return;
        }
        for (int i = 0; i < media.size(); i++) {
            ShareMedia m = media.get(i);
            if (mediaMapper.bindNew(m.getId(), shareId, userId, i) != 1) {
                throw new ShareException("媒体已被使用，请重新上传");
            }
            m.setShareId(shareId);
            m.setSortOrder(i);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public List<ShareMedia> sync(Long shareId, Long userId, List<String> tokens) {
        List<ShareMedia> existing = listEntities(shareId);
        if (tokens == null) {
            // 不传 mediaTokens 表示不改动媒体
            return existing;
        }
        List<String> cleaned = normalizeTokens(tokens);
        if (new HashSet<>(cleaned).size() != cleaned.size()) {
            throw new ShareException("媒体不能重复添加");
        }
        Map<String, ShareMedia> existingByToken = new HashMap<>();
        for (ShareMedia m : existing) {
            existingByToken.put(m.getToken(), m);
        }
        List<String> newTokens = new ArrayList<>();
        for (String token : cleaned) {
            if (!existingByToken.containsKey(token)) {
                if (!isValidToken(token)) {
                    throw new ShareException("部分媒体不存在或已失效，请重新上传");
                }
                newTokens.add(token);
            }
        }
        List<ShareMedia> newRows = resolveNewMedia(userId, newTokens);
        Map<String, ShareMedia> newByToken = new HashMap<>();
        for (ShareMedia m : newRows) {
            newByToken.put(m.getToken(), m);
        }
        List<ShareMedia> finalList = new ArrayList<>(cleaned.size());
        for (String token : cleaned) {
            ShareMedia m = existingByToken.get(token);
            if (m == null) {
                m = newByToken.get(token);
            }
            if (m == null) {
                throw new ShareException("部分媒体不存在或已失效，请重新上传");
            }
            finalList.add(m);
        }
        validateComposition(finalList);

        Set<String> keep = new HashSet<>(cleaned);
        List<String> removedTokens = new ArrayList<>();
        for (ShareMedia m : existing) {
            if (!keep.contains(m.getToken())) {
                if (mediaMapper.deleteById(m.getId()) == 1) {
                    removedTokens.add(m.getToken());
                }
            }
        }
        for (int i = 0; i < finalList.size(); i++) {
            ShareMedia m = finalList.get(i);
            if (Objects.equals(m.getShareId(), shareId)) {
                if (!Objects.equals(m.getSortOrder(), i)) {
                    mediaMapper.updateSortOrder(m.getId(), shareId, i);
                    m.setSortOrder(i);
                }
            } else {
                if (mediaMapper.bindNew(m.getId(), shareId, userId, i) != 1) {
                    throw new ShareException("媒体已被使用，请重新上传");
                }
                m.setShareId(shareId);
                m.setSortOrder(i);
            }
        }
        for (String token : removedTokens) {
            deleteFile(filePath(token));
        }
        return finalList;
    }

    // ---------- 清理 ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int cleanupExpired() {
        LocalDateTime cutoff = LocalDateTime.now().minusHours(UNBOUND_TTL_HOURS);
        List<ShareMedia> expired = mediaMapper.selectExpiredUnbound(cutoff);
        if (expired == null || expired.isEmpty()) {
            return 0;
        }
        int count = 0;
        for (ShareMedia m : expired) {
            // 删除时再确认一次仍未绑定，避免和刚发布的分享抢同一条记录
            if (mediaMapper.deleteUnboundById(m.getId()) == 1) {
                deleteFile(filePath(m.getToken()));
                count++;
            }
        }
        return count;
    }

    // ---------- 校验 ----------

    static void validateComposition(List<ShareMedia> media) {
        int images = 0;
        int videos = 0;
        for (ShareMedia m : media) {
            if (Objects.equals(m.getType(), ShareMedia.TYPE_IMAGE)) {
                images++;
            } else if (Objects.equals(m.getType(), ShareMedia.TYPE_VIDEO)) {
                videos++;
            } else {
                throw new ShareException("媒体类型不合法");
            }
        }
        if (images > 0 && videos > 0) {
            throw new ShareException("图片和视频不能同时发布");
        }
        if (images > MAX_IMAGES) {
            throw new ShareException("每条分享最多上传 " + MAX_IMAGES + " 张图片");
        }
        if (videos > MAX_VIDEOS) {
            throw new ShareException("每条分享最多上传 " + MAX_VIDEOS + " 个视频");
        }
    }

    static List<String> normalizeTokens(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return List.of();
        }
        List<String> cleaned = new ArrayList<>();
        for (String token : tokens) {
            if (token == null) {
                continue;
            }
            String t = token.strip();
            if (!t.isEmpty()) {
                cleaned.add(t);
            }
        }
        return cleaned;
    }

    static boolean isValidToken(String token) {
        return token != null && TOKEN_PATTERN.matcher(token).matches();
    }

    /** 按内容识别图片，只读文件头拿格式和尺寸，不整张解码 */
    static ImageInfo inspectImage(byte[] raw) {
        try (ImageInputStream stream = ImageIO.createImageInputStream(new ByteArrayInputStream(raw))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (readers == null || !readers.hasNext()) {
                throw new IllegalArgumentException(IMAGE_HINT);
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String contentType = imageContentType(reader.getFormatName());
                if (contentType == null) {
                    throw new IllegalArgumentException("不支持这种图片格式，请换一张 JPG、PNG、GIF、WebP 或 BMP");
                }
                long width = reader.getWidth(0);
                long height = reader.getHeight(0);
                if (width <= 0 || height <= 0) {
                    throw new IllegalArgumentException(IMAGE_HINT);
                }
                if (width * height > MAX_IMAGE_PIXELS) {
                    throw new IllegalArgumentException("图片尺寸太大，请换一张小一点的");
                }
                return new ImageInfo((int) width, (int) height, contentType);
            } finally {
                reader.dispose();
            }
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            log.warn("分享图片解码失败: {}", e.getMessage());
            throw new IllegalArgumentException(IMAGE_HINT);
        }
    }

    static String imageContentType(String format) {
        if (format == null) {
            return null;
        }
        return switch (format.toLowerCase(Locale.ROOT)) {
            case "jpeg", "jpg" -> "image/jpeg";
            case "png" -> "image/png";
            case "gif" -> "image/gif";
            case "webp" -> "image/webp";
            case "bmp" -> "image/bmp";
            default -> null;
        };
    }

    /** 按文件头识别视频：只接受浏览器能直接播放的 MP4 与 WebM */
    static VideoInfo inspectVideo(byte[] head, long fileSize) {
        if (fileSize < 12 || head == null || head.length < 12) {
            throw new IllegalArgumentException("仅支持 MP4 或 WebM 格式的视频");
        }
        // MP4 / MOV：前 8 字节是 [4 字节长度]["ftyp"]，接着 4 字节是主品牌
        if (head[4] == 'f' && head[5] == 't' && head[6] == 'y' && head[7] == 'p') {
            String brand = new String(head, 8, 4, StandardCharsets.US_ASCII);
            if ("qt  ".equals(brand)) {
                throw new IllegalArgumentException("暂不支持 MOV 视频，请先转换成 MP4 或 WebM");
            }
            if (brand.startsWith("hei") || brand.startsWith("mif") || brand.startsWith("msf") || brand.startsWith("avif")) {
                throw new IllegalArgumentException("这不是视频文件");
            }
            return new VideoInfo("video/mp4");
        }
        // WebM：EBML 文件头，且文档类型是 webm
        if ((head[0] & 0xFF) == 0x1A && (head[1] & 0xFF) == 0x45
                && (head[2] & 0xFF) == 0xDF && (head[3] & 0xFF) == 0xA3) {
            int length = Math.min(head.length, 64);
            String header = new String(head, 0, length, StandardCharsets.ISO_8859_1);
            if (header.contains("webm")) {
                return new VideoInfo("video/webm");
            }
            throw new IllegalArgumentException("暂不支持这种视频，请转换成 MP4 或 WebM");
        }
        throw new IllegalArgumentException("仅支持 MP4 或 WebM 格式的视频");
    }

    private static byte[] readHead(MultipartFile file, int max) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(max);
        } catch (IOException e) {
            throw new IllegalArgumentException("视频读取失败，请重试");
        }
    }

    // ---------- 文件与转换 ----------

    /** 32 位随机十六进制，猜不到 */
    static String newToken() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    Path filePath(String token) {
        return root.resolve(token);
    }

    private void ensureDir() {
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new IllegalStateException("无法创建媒体目录：" + root);
        }
    }

    private void deleteFile(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (IOException e) {
            log.warn("删除媒体文件失败 {}: {}", path, e.getMessage());
        }
    }

    private static List<ShareMediaVO> toVOs(List<ShareMedia> rows) {
        if (rows == null || rows.isEmpty()) {
            return List.of();
        }
        List<ShareMediaVO> list = new ArrayList<>(rows.size());
        for (ShareMedia row : rows) {
            list.add(toVO(row));
        }
        return list;
    }

    static ShareMediaVO toVO(ShareMedia media) {
        ShareMediaVO vo = new ShareMediaVO();
        vo.setToken(media.getToken());
        vo.setUrl(URL_PREFIX + media.getToken());
        vo.setType(media.getType());
        vo.setContentType(media.getContentType());
        vo.setSize(media.getFileSize());
        vo.setWidth(media.getWidth());
        vo.setHeight(media.getHeight());
        return vo;
    }

    private static Long currentUserId() {
        Long id = BaseContext.getCurrentId();
        if (id == null || id <= 0) {
            throw new InsufficientPermissionsException("未登录或登录已过期");
        }
        return id;
    }

    record ImageInfo(int width, int height, String contentType) {
    }

    record VideoInfo(String contentType) {
    }
}
