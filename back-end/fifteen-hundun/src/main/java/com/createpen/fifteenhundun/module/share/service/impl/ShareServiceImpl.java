package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.common.exception.MyException.ShareException;
import com.createpen.fifteenhundun.common.exception.MyException.UserNotFoundException;
import com.createpen.fifteenhundun.module.share.mapper.ShareMapper;
import com.createpen.fifteenhundun.module.share.mapper.ShareReactionMapper;
import com.createpen.fifteenhundun.module.share.pojo.DTO.SharePublishDTO;
import com.createpen.fifteenhundun.module.share.pojo.Entity.Share;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareMedia;
import com.createpen.fifteenhundun.module.share.pojo.VO.PageResult;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareMediaVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareReactionVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareVO;
import com.createpen.fifteenhundun.module.share.service.SafeUrl;
import com.createpen.fifteenhundun.module.share.service.ShareMediaService;
import com.createpen.fifteenhundun.module.share.service.ShareNotificationService;
import com.createpen.fifteenhundun.module.share.service.ShareService;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_ADMIN;
import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_SUPER_ADMIN;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.Share.STATUS_DELETED;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.Share.STATUS_NORMAL;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.Share.TYPE_LINK;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.Share.TYPE_TEXT;

/**
 * 分享：发布 / 修改 / 删除 / 时间流 / 点赞 / 收藏
 * <p>
 * 权限约定：作者可修改、删除自己的分享；管理员可删除任何人的分享并恢复已删除的分享；
 * 所有人（含管理员）发布时同样受新用户冷静期约束。
 */
@Slf4j
@Service
public class ShareServiceImpl implements ShareService {

    /** 新用户冷静期：注册后这段时间内不能发布，挡住"注册即刷屏"的脚本 */
    static final int NEW_USER_COOLDOWN_MINUTES = 10;
    static final int LINK_COMMENT_MAX = 500;
    static final int TEXT_MAX = 2000;
    static final int MAX_PAGE_SIZE = 50;

    private final ShareMapper shareMapper;
    private final ShareReactionMapper reactionMapper;
    private final UserMapper userMapper;
    private final ShareNotificationService notificationService;
    private final ShareMediaService mediaService;

    public ShareServiceImpl(ShareMapper shareMapper, ShareReactionMapper reactionMapper, UserMapper userMapper,
                            ShareNotificationService notificationService, ShareMediaService mediaService) {
        this.shareMapper = shareMapper;
        this.reactionMapper = reactionMapper;
        this.userMapper = userMapper;
        this.notificationService = notificationService;
        this.mediaService = mediaService;
    }

    // ---------- 发布 / 修改 / 删除 ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareVO publish(SharePublishDTO dto) {
        Long userId = currentUserId();
        User user = requireUser(userId);
        if (isInCooldown(user, LocalDateTime.now())) {
            throw new ShareException("注册后 " + NEW_USER_COOLDOWN_MINUTES + " 分钟内暂不能发布，先去逛逛别人的分享吧");
        }
        Integer type = dto == null ? null : dto.getType();
        if (type == null) {
            throw new ShareException("请选择分享类型");
        }
        // 先校验并取出本次要绑定的新媒体（归属当前用户、未绑定、数量合法）
        List<ShareMedia> newMedia = mediaService.resolveNewMedia(userId, dto.getMediaTokens());
        if (newMedia == null) {
            newMedia = Collections.emptyList();
        }
        Share share = new Share();
        share.setUserId(userId);
        share.setType(type);
        applyContent(share, dto, type, !newMedia.isEmpty());
        share.setStatus(STATUS_NORMAL);
        share.setLikeCount(0);
        shareMapper.insertShare(share);
        mediaService.bindNew(share.getId(), userId, newMedia);
        return toVO(requireRow(share.getId()), false, false, listMedia(share.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareVO update(Long id, SharePublishDTO dto) {
        Long userId = currentUserId();
        ShareRow existing = requireRow(id);
        if (Objects.equals(existing.getStatus(), STATUS_DELETED)) {
            throw new ShareException("分享不存在或已删除");
        }
        if (!Objects.equals(existing.getUserId(), userId)) {
            throw new ShareException("只能修改自己的分享");
        }
        if (dto == null) {
            throw new ShareException("内容不能为空");
        }
        if (dto.getType() != null && !Objects.equals(dto.getType(), existing.getType())) {
            throw new ShareException("不能更改分享类型");
        }
        List<String> tokens = dto.getMediaTokens();
        boolean hasMedia = hasMediaAfterEdit(tokens, mediaService.listEntities(id));
        Share share = new Share();
        share.setId(id);
        share.setUserId(userId);
        share.setType(existing.getType());
        applyContent(share, dto, existing.getType(), hasMedia);
        shareMapper.updateShareContent(share);
        mediaService.sync(id, userId, tokens);
        return toVO(requireRow(id), false, false, listMedia(id));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Long userId = currentUserId();
        ShareRow existing = requireRow(id);
        if (Objects.equals(existing.getStatus(), STATUS_DELETED)) {
            throw new ShareException("分享不存在或已删除");
        }
        boolean owner = Objects.equals(existing.getUserId(), userId);
        if (!owner) {
            requireAdmin(userId);
        }
        shareMapper.softDelete(id, userId, LocalDateTime.now());
        // 分享删除后，与它相关的通知一并撤回
        notificationService.onShareDeleted(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void restore(Long id) {
        Long userId = currentUserId();
        requireAdmin(userId);
        ShareRow existing = requireRow(id);
        if (!Objects.equals(existing.getStatus(), STATUS_DELETED)) {
            throw new ShareException("该分享未被删除");
        }
        shareMapper.restore(id);
    }

    // ---------- 查询 ----------

    @Override
    public PageResult<ShareVO> feed(int page, int size) {
        currentUserId();
        int[] p = normalizePage(page, size);
        long total = shareMapper.countByStatus(STATUS_NORMAL, null);
        List<ShareVO> list = decorate(shareMapper.selectRows(STATUS_NORMAL, null, offset(p[0], p[1]), p[1]));
        return new PageResult<>(p[0], p[1], total, hasMore(p[0], p[1], total), list);
    }

    @Override
    public PageResult<ShareVO> byUser(Long userId, int page, int size) {
        currentUserId();
        requireUser(userId);
        int[] p = normalizePage(page, size);
        long total = shareMapper.countByStatus(STATUS_NORMAL, userId);
        List<ShareVO> list = decorate(shareMapper.selectRows(STATUS_NORMAL, userId, offset(p[0], p[1]), p[1]));
        return new PageResult<>(p[0], p[1], total, hasMore(p[0], p[1], total), list);
    }

    @Override
    public PageResult<ShareVO> search(String keyword, int page, int size) {
        currentUserId();
        List<String> patterns = toLikePatterns(keyword);
        int[] p = normalizePage(page, size);
        long total = shareMapper.countSearch(patterns);
        List<ShareVO> list = decorate(shareMapper.selectSearchRows(patterns, offset(p[0], p[1]), p[1]));
        return new PageResult<>(p[0], p[1], total, hasMore(p[0], p[1], total), list);
    }

    @Override
    public PageResult<ShareVO> favorites(int page, int size) {
        Long userId = currentUserId();
        int[] p = normalizePage(page, size);
        long total = shareMapper.countFavorites(userId);
        List<ShareVO> list = decorate(shareMapper.selectFavoriteRows(userId, offset(p[0], p[1]), p[1]));
        list.forEach(vo -> vo.setFavorited(true));
        return new PageResult<>(p[0], p[1], total, hasMore(p[0], p[1], total), list);
    }

    @Override
    public PageResult<ShareVO> deleted(int page, int size) {
        requireAdmin(currentUserId());
        int[] p = normalizePage(page, size);
        long total = shareMapper.countByStatus(STATUS_DELETED, null);
        List<ShareVO> list = decorate(shareMapper.selectRows(STATUS_DELETED, null, offset(p[0], p[1]), p[1]));
        return new PageResult<>(p[0], p[1], total, hasMore(p[0], p[1], total), list);
    }

    @Override
    public ShareVO requireVisible(Long id) {
        currentUserId();
        return toVO(requireRow(id), false, false, listMedia(id));
    }

    // ---------- 点赞 / 收藏 ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareReactionVO toggleLike(Long id, boolean like) {
        Long userId = currentUserId();
        ShareRow share = requireNormal(id);
        if (like) {
            // INSERT IGNORE 保证幂等：重复点赞不会让计数多加一次
            int inserted = reactionMapper.insertLike(id, userId, LocalDateTime.now());
            if (inserted == 1) {
                reactionMapper.changeLikeCount(id, 1);
                // 通知分享作者；作者自己点赞时由通知服务忽略
                notificationService.onLiked(id, share.getUserId(), userId);
            }
        } else {
            int removed = reactionMapper.deleteLike(id, userId);
            if (removed == 1) {
                reactionMapper.changeLikeCount(id, -1);
                // 取消点赞后撤回之前的通知
                notificationService.onUnliked(id, userId);
            }
        }
        return reactionState(id, userId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareReactionVO toggleFavorite(Long id, boolean favorite) {
        Long userId = currentUserId();
        requireNormal(id);
        if (favorite) {
            reactionMapper.insertFavorite(id, userId, LocalDateTime.now());
        } else {
            reactionMapper.deleteFavorite(id, userId);
        }
        return reactionState(id, userId);
    }

    // ---------- 内部工具 ----------

    /** 一次搜索最多几个关键词；超过的忽略，避免拼出过长的 SQL */
    static final int MAX_SEARCH_TERMS = 5;
    /** 单个关键词的最大长度 */
    static final int MAX_SEARCH_TERM_LENGTH = 30;

    /**
     * 把用户输入拆成 LIKE 匹配串：按空白拆分、去掉空项、每个词两侧加 %。
     * % 和 _ 在 LIKE 里有特殊含义，这里转义成普通字符（SQL 里配合 ESCAPE '/' 使用），
     * 否则输入一个 % 就能匹配到所有分享
     */
    static List<String> toLikePatterns(String keyword) {
        List<String> terms = new ArrayList<>();
        if (keyword != null) {
            for (String raw : keyword.strip().split("\\s+")) {
                String term = raw.strip();
                if (term.isEmpty()) {
                    continue;
                }
                if (term.length() > MAX_SEARCH_TERM_LENGTH) {
                    term = term.substring(0, MAX_SEARCH_TERM_LENGTH);
                }
                terms.add("%" + escapeLike(term) + "%");
                if (terms.size() == MAX_SEARCH_TERMS) {
                    break;
                }
            }
        }
        if (terms.isEmpty()) {
            throw new ShareException("请输入搜索关键词");
        }
        return terms;
    }

    /** 转义 LIKE 的通配符和转义符本身 */
    static String escapeLike(String text) {
        return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    /**
     * 按类型填充内容并做跨字段校验
     *
     * @param type     发布时取自入参；修改时取自数据库（类型不可改）
     * @param hasMedia 这条分享是否带有图片或视频；带媒体时纯文字分享可以不写正文
     */
    void applyContent(Share target, SharePublishDTO dto, Integer type, boolean hasMedia) {
        if (dto == null) {
            throw new ShareException("内容不能为空");
        }
        String content = trimToNull(dto.getContent());
        if (Objects.equals(type, TYPE_LINK)) {
            try {
                target.setUrl(SafeUrl.normalize(dto.getUrl()));
            } catch (IllegalArgumentException e) {
                throw new ShareException(e.getMessage());
            }
            target.setTitle(trimToNull(dto.getTitle()));
            target.setSummary(trimToNull(dto.getSummary()));
            target.setContent(content);
            // 链接分享仍然要写一句推荐语，附件只是补充
            if (content == null) {
                throw new ShareException("请写一两句推荐语");
            }
            if (content.length() > LINK_COMMENT_MAX) {
                throw new ShareException("推荐语最多 " + LINK_COMMENT_MAX + " 字");
            }
        } else if (Objects.equals(type, TYPE_TEXT)) {
            target.setUrl(null);
            target.setTitle(null);
            target.setSummary(null);
            target.setContent(content);
            if (content == null && !hasMedia) {
                throw new ShareException("请输入内容");
            }
            if (content != null && content.length() > TEXT_MAX) {
                throw new ShareException("内容最多 " + TEXT_MAX + " 字");
            }
        } else {
            throw new ShareException("分享类型不合法");
        }
    }

    /** 编辑后是否还有媒体：不传 mediaTokens 表示保持不变，传了则以列表里是否有非空 token 为准 */
    static boolean hasMediaAfterEdit(List<String> tokens, List<ShareMedia> existing) {
        if (tokens == null) {
            return existing != null && !existing.isEmpty();
        }
        for (String token : tokens) {
            if (token != null && !token.isBlank()) {
                return true;
            }
        }
        return false;
    }

    static boolean isInCooldown(User user, LocalDateTime now) {
        return user.getCreatedAt() != null
                && user.getCreatedAt().plusMinutes(NEW_USER_COOLDOWN_MINUTES).isAfter(now);
    }

    private ShareReactionVO reactionState(Long id, Long userId) {
        ShareRow row = requireRow(id);
        boolean liked = !reactionMapper.selectLikedShareIds(userId, Collections.singletonList(id)).isEmpty();
        boolean favorited = reactionMapper.countFavorite(id, userId) > 0;
        return new ShareReactionVO(liked, favorited, row.getLikeCount());
    }

    /** 为当前用户补充"是否点赞 / 是否收藏"标记，并批量带上媒体 */
    private List<ShareVO> decorate(List<ShareRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return Collections.emptyList();
        }
        Long userId = currentUserId();
        List<Long> ids = rows.stream().map(ShareRow::getId).toList();
        Set<Long> liked = new HashSet<>(reactionMapper.selectLikedShareIds(userId, ids));
        Set<Long> favorited = new HashSet<>(reactionMapper.selectFavoriteShareIds(userId, ids));
        Map<Long, List<ShareMediaVO>> mediaMap = mediaService.mapByShares(ids);
        if (mediaMap == null) {
            mediaMap = Collections.emptyMap();
        }
        Map<Long, List<ShareMediaVO>> finalMediaMap = mediaMap;
        return rows.stream()
                .map(row -> toVO(row, liked.contains(row.getId()), favorited.contains(row.getId()),
                        finalMediaMap.get(row.getId())))
                .toList();
    }

    private List<ShareMediaVO> listMedia(Long shareId) {
        List<ShareMediaVO> list = mediaService.listByShare(shareId);
        return list == null ? Collections.emptyList() : list;
    }

    private static ShareVO toVO(ShareRow row, boolean liked, boolean favorited, List<ShareMediaVO> media) {
        ShareVO vo = new ShareVO();
        vo.setId(row.getId());
        vo.setUserId(row.getUserId());
        vo.setType(row.getType());
        vo.setUrl(row.getUrl());
        vo.setTitle(row.getTitle());
        vo.setSummary(row.getSummary());
        vo.setContent(row.getContent());
        vo.setMedia(media == null ? Collections.emptyList() : media);
        vo.setLikeCount(row.getLikeCount());
        vo.setCommentCount(row.getCommentCount() == null ? 0 : row.getCommentCount());
        vo.setLiked(liked);
        vo.setFavorited(favorited);
        vo.setCreatedAt(row.getCreatedAt());
        vo.setEdited(row.getUpdatedAt() != null && row.getCreatedAt() != null
                && row.getUpdatedAt().isAfter(row.getCreatedAt()));
        vo.setDeletedAt(row.getDeletedAt());
        ShareVO.Author author = new ShareVO.Author();
        author.setId(row.getAuthorId());
        author.setUsername(row.getAuthorUsername());
        author.setNickname(row.getAuthorNickname());
        author.setAvatarUrl(row.getAuthorAvatarUrl());
        vo.setAuthor(author);
        return vo;
    }

    private ShareRow requireRow(Long id) {
        if (id == null || id <= 0) {
            throw new ShareException("分享不存在");
        }
        ShareRow row = shareMapper.selectRowById(id);
        if (row == null) {
            throw new ShareException("分享不存在");
        }
        return row;
    }

    /** 点赞、收藏只允许作用于正常状态的分享；返回这条分享，调用方需要作者等信息 */
    private ShareRow requireNormal(Long id) {
        ShareRow row = requireRow(id);
        if (!Objects.equals(row.getStatus(), STATUS_NORMAL)) {
            throw new ShareException("分享不存在或已删除");
        }
        return row;
    }

    private User requireUser(Long userId) {
        if (userId == null || userId <= 0) {
            throw new UserNotFoundException("用户不存在");
        }
        User user = userMapper.selectUserById(userId);
        if (user == null) {
            throw new UserNotFoundException("用户不存在");
        }
        return user;
    }

    /** 以数据库中的最新状态判断管理员身份，不信任缓存或请求参数 */
    private void requireAdmin(Long userId) {
        User user = requireUser(userId);
        Integer status = user.getStatus();
        if (status == null || (status != STATUS_ADMIN && status != STATUS_SUPER_ADMIN)) {
            throw new InsufficientPermissionsException("权限不足");
        }
    }

    private static Long currentUserId() {
        Long id = BaseContext.getCurrentId();
        if (id == null || id <= 0) {
            throw new InsufficientPermissionsException("未登录或登录已过期");
        }
        return id;
    }

    private static int[] normalizePage(int page, int size) {
        int p = Math.max(1, page);
        int s = Math.max(1, Math.min(MAX_PAGE_SIZE, size));
        return new int[]{p, s};
    }

    private static int offset(int page, int size) {
        return (page - 1) * size;
    }

    private static boolean hasMore(int page, int size, long total) {
        return (long) page * size < total;
    }

    private static String trimToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = s.strip();
        return t.isEmpty() ? null : t;
    }
}
