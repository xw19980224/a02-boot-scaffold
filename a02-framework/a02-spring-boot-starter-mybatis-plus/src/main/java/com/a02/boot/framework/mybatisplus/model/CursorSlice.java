package com.a02.boot.framework.mybatisplus.model;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

/**
 * 按单个唯一键升序读取的一批记录，适合不需要总数的导出或“加载更多”。
 *
 * @param records 当前批次，不包含用于探测下一批的额外一行
 * @param nextCursor 还有数据时为本批末行的键，否则为 null
 * @param <T> 实体类型
 * @param <K> 游标列类型
 */
public record CursorSlice<T, K>(List<T> records, K nextCursor) {

    /**
     * 通过分页插件只查第一页，跳过 COUNT。每次使用相同筛选条件，并将
     * {@link #nextCursor()} 传给下次调用。返回 null 游标时停止。
     * 游标列应有索引。多次查询不构成快照，期间新增或修改的记录可能影响结果。
     *
     * @param mapper 实体 Mapper，需要启用 MyBatis-Plus 分页插件
     * @param key 非空、唯一、不会变化的列，例如 Order::getId
     * @param after 上批游标（不包含），首批传 null
     * @param size 每批返回的最大条数，须为正数且小于 Integer.MAX_VALUE
     * @param filter 可选的分组筛选条件，只设置 WHERE 谓词，不指定排序或分页
     * @param <T> 实体类型
     * @param <K> 游标列类型
     * @return 当前批次和下一批游标
     */
    public static <T, K> CursorSlice<T, K> fetch(BaseMapper<T> mapper, SFunction<T, K> key,
                                                  K after, int size, Consumer<LambdaQueryWrapper<T>> filter) {
        if (size <= 0 || size == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("每批条数必须在 1 到 2147483646 之间");
        }
        LambdaQueryWrapper<T> query = Wrappers.lambdaQuery();
        if (filter != null) {
            query.and(group -> {
                filter.accept(group);
                // 可选条件全都未命中时，避免 MyBatis-Plus 生成空括号。
                if (group.isEmptyOfNormal()) {
                    group.isNotNull(key);
                }
            });
        }
        query.gt(after != null, key, after).orderByAsc(key);
        Page<T> page = new Page<>(1, size + 1L, false);
        List<T> rows = mapper.selectList(page, query);
        if (page.getSize() < size + 1L) {
            throw new IllegalStateException("分页插件的单页上限至少应为每批条数加一");
        }
        if (rows.size() <= size) {
            return new CursorSlice<>(List.copyOf(rows), null);
        }
        K next = Objects.requireNonNull(key.apply(rows.get(size - 1)), "末行游标不能为空");
        return new CursorSlice<>(List.copyOf(rows.subList(0, size)), next);
    }
}
