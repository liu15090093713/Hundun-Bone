package com.createpen.fifteenhundun.module.share.pojo.VO;

import java.util.List;

/**
 * 分页结果
 *
 * @param page    页码，从 1 开始
 * @param size    每页条数
 * @param total   总条数
 * @param hasMore 是否还有下一页
 */
public record PageResult<T>(int page, int size, long total, boolean hasMore, List<T> list) {
}
