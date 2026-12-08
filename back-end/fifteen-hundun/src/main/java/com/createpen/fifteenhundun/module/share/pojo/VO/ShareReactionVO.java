package com.createpen.fifteenhundun.module.share.pojo.VO;

/**
 * 点赞/收藏操作后的最新状态
 */
public record ShareReactionVO(Boolean liked, Boolean favorited, Integer likeCount) {
}
