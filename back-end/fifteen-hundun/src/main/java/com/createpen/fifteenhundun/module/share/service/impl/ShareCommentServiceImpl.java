package com.createpen.fifteenhundun.module.share.service.impl;

import com.createpen.fifteenhundun.common.context.BaseContext;
import com.createpen.fifteenhundun.common.exception.MyException.InsufficientPermissionsException;
import com.createpen.fifteenhundun.common.exception.MyException.ShareException;
import com.createpen.fifteenhundun.common.exception.MyException.UserNotFoundException;
import com.createpen.fifteenhundun.module.share.mapper.ShareCommentMapper;
import com.createpen.fifteenhundun.module.share.mapper.ShareMapper;
import com.createpen.fifteenhundun.module.share.pojo.DTO.ShareCommentDTO;
import com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareCommentRow;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareCommentVO;
import com.createpen.fifteenhundun.module.share.pojo.VO.ShareRow;
import com.createpen.fifteenhundun.module.share.service.ShareCommentService;
import com.createpen.fifteenhundun.module.share.service.ShareNotificationService;
import com.createpen.fifteenhundun.module.user.mapper.UserMapper;
import com.createpen.fifteenhundun.module.user.pojo.Entity.User;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_ADMIN;
import static com.createpen.fifteenhundun.common.constant.status.UserStatusConstant.STATUS_SUPER_ADMIN;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.Share.STATUS_NORMAL;
import static com.createpen.fifteenhundun.module.share.pojo.Entity.ShareComment.STATUS_DELETED;

@Slf4j
@Service
public class ShareCommentServiceImpl implements ShareCommentService {

    private final ShareCommentMapper commentMapper;
    private final ShareMapper shareMapper;
    private final UserMapper userMapper;
    private final ShareNotificationService notificationService;

    public ShareCommentServiceImpl(ShareCommentMapper commentMapper, ShareMapper shareMapper, UserMapper userMapper,
                                   ShareNotificationService notificationService) {
        this.commentMapper = commentMapper;
        this.shareMapper = shareMapper;
        this.userMapper = userMapper;
        this.notificationService = notificationService;
    }

    // ---------- 查询 ----------

    @Override
    public List<ShareCommentVO> list(Long shareId) {
        Long userId = currentUserId();
        requireNormalShare(shareId);
        List<ShareCommentRow> rows = commentMapper.selectByShareId(shareId);
        if (rows == null || rows.isEmpty()) {
            return new ArrayList<>();
        }
        int total = commentMapper.countByShareId(shareId);

        Map<Long, ShareCommentVO> topLevels = new LinkedHashMap<>();
        // 先建好一级评论的节点，回复才能正确归位（回复的 parent 一定排在它前面）
        for (ShareCommentRow row : rows) {
            if (row.getParentId() == null) {
                topLevels.put(row.getId(), toVO(row, total));
            }
        }
        for (ShareCommentRow row : rows) {
            if (row.getParentId() == null) {
                continue;
            }
            ShareCommentVO parent = topLevels.get(row.getParentId());
            // 已删除的回复不展示；父评论不存在（数据异常）时丢弃
            if (parent == null || Objects.equals(row.getStatus(), STATUS_DELETED)) {
                continue;
            }
            parent.getReplies().add(toVO(row, total));
        }
        List<ShareCommentVO> result = new ArrayList<>();
        for (ShareCommentVO vo : topLevels.values()) {
            // 已删除的一级评论：只有下面还有回复时才保留占位，否则整条不显示
            if (Boolean.TRUE.equals(vo.getDeleted()) && vo.getReplies().isEmpty()) {
                continue;
            }
            result.add(vo);
        }
        return result;
    }

    // ---------- 发表 / 修改 / 删除 ----------

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareCommentVO add(Long shareId, ShareCommentDTO dto) {
        Long userId = currentUserId();
        ShareRow share = requireNormalShare(shareId);
        User user = requireUser(userId);
        // 与发布分享相同的冷静期，挡住刚注册就刷评论的脚本
        if (ShareServiceImpl.isInCooldown(user, LocalDateTime.now())) {
            throw new ShareException("注册后 " + ShareServiceImpl.NEW_USER_COOLDOWN_MINUTES
                    + " 分钟内暂不能评论，先去逛逛别人的分享吧");
        }
        String content = requireContent(dto == null ? null : dto.getContent());

        ShareComment comment = new ShareComment();
        comment.setShareId(shareId);
        comment.setUserId(userId);
        comment.setContent(content);
        comment.setStatus(STATUS_NORMAL);
        comment.setCreatedAt(LocalDateTime.now());
        comment.setUpdatedAt(null);

        Long parentId = dto.getParentId();
        Long parentUserId = null;
        if (parentId != null) {
            ShareCommentRow parent = requireComment(shareId, parentId);
            parentUserId = parent.getUserId();
            if (parent.getParentId() != null) {
                throw new ShareException("只能回复一级评论，不能再回复回复");
            }
            if (Objects.equals(parent.getStatus(), STATUS_DELETED)) {
                throw new ShareException("要回复的评论已被删除");
            }
            comment.setParentId(parentId);
            // 回复别人时记下被回复人；回复自己的一级评论时不需要
            if (!Objects.equals(parent.getUserId(), userId)) {
                comment.setReplyToUserId(parent.getUserId());
            }
        }
        commentMapper.insert(comment);
        // 通知：一级评论通知分享作者，回复只通知被回复的人；接收人是评论人自己时由通知服务忽略
        notificationService.onCommented(comment, parentId != null ? parentUserId : share.getUserId());
        List<ShareCommentVO> tree = list(shareId);
        return find(tree, comment.getId());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ShareCommentVO update(Long shareId, Long commentId, ShareCommentDTO dto) {
        Long userId = currentUserId();
        ShareCommentRow existing = requireComment(shareId, commentId);
        if (!Objects.equals(existing.getUserId(), userId)) {
            throw new ShareException("只能修改自己的评论");
        }
        if (Objects.equals(existing.getStatus(), STATUS_DELETED)) {
            throw new ShareException("评论已被删除");
        }
        if (dto != null && dto.getParentId() != null && !Objects.equals(dto.getParentId(), existing.getParentId())) {
            throw new ShareException("不能更改回复对象");
        }
        commentMapper.updateContent(commentId, requireContent(dto == null ? null : dto.getContent()), LocalDateTime.now());
        List<ShareCommentVO> tree = list(shareId);
        return find(tree, commentId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long shareId, Long commentId) {
        Long userId = currentUserId();
        ShareCommentRow existing = requireComment(shareId, commentId);
        if (Objects.equals(existing.getStatus(), STATUS_DELETED)) {
            return;
        }
        if (!Objects.equals(existing.getUserId(), userId)) {
            requireAdmin(userId);
        }
        commentMapper.softDelete(commentId, LocalDateTime.now());
        // 评论删除后，它产生的通知一并撤回
        notificationService.onCommentDeleted(commentId);
    }

    // ---------- 内部工具 ----------

    private static ShareCommentVO toVO(ShareCommentRow row, int total) {
        ShareCommentVO vo = new ShareCommentVO();
        vo.setId(row.getId());
        vo.setShareId(row.getShareId());
        vo.setUserId(row.getUserId());
        vo.setParentId(row.getParentId());
        vo.setContent(row.getContent());
        vo.setCreatedAt(row.getCreatedAt());
        vo.setEdited(row.getUpdatedAt() != null && row.getCreatedAt() != null
                && row.getUpdatedAt().isAfter(row.getCreatedAt()));
        vo.setDeleted(Objects.equals(row.getStatus(), STATUS_DELETED));
        vo.setTotal(total);
        ShareCommentVO.Author author = new ShareCommentVO.Author();
        author.setId(row.getUserId());
        author.setUsername(row.getAuthorUsername());
        author.setNickname(row.getAuthorNickname());
        vo.setAuthor(author);
        if (row.getReplyToUserId() != null) {
            vo.setReplyToName(displayName(row.getReplyToNickname(), row.getReplyToUsername()));
        }
        return vo;
    }

    private static String displayName(String nickname, String username) {
        return nickname != null && !nickname.isBlank() ? nickname : username;
    }

    private static ShareCommentVO find(List<ShareCommentVO> tree, Long id) {
        for (ShareCommentVO top : tree) {
            if (Objects.equals(top.getId(), id)) {
                return top;
            }
            for (ShareCommentVO reply : top.getReplies()) {
                if (Objects.equals(reply.getId(), id)) {
                    return reply;
                }
            }
        }
        throw new ShareException("评论不存在");
    }

    private static String requireContent(String content) {
        String trimmed = content == null ? "" : content.strip();
        if (trimmed.isEmpty()) {
            throw new ShareException("请输入评论内容");
        }
        if (trimmed.length() > 500) {
            throw new ShareException("评论最多 500 字");
        }
        return trimmed;
    }

    private ShareRow requireNormalShare(Long shareId) {
        if (shareId == null || shareId <= 0) {
            throw new ShareException("分享不存在");
        }
        ShareRow row = shareMapper.selectRowById(shareId);
        if (row == null || !Objects.equals(row.getStatus(), STATUS_NORMAL)) {
            throw new ShareException("分享不存在或已删除");
        }
        return row;
    }

    /** 评论必须属于这条分享，防止用 A 分享的评论 ID 去操作 B 分享 */
    private ShareCommentRow requireComment(Long shareId, Long commentId) {
        if (commentId == null || commentId <= 0) {
            throw new ShareException("评论不存在");
        }
        ShareCommentRow row = commentMapper.selectById(commentId);
        if (row == null || !Objects.equals(row.getShareId(), shareId)) {
            throw new ShareException("评论不存在");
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
}
