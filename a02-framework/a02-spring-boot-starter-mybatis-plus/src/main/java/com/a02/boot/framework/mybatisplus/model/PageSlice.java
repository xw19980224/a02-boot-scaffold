package com.a02.boot.framework.mybatisplus.model;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Function;

/**
 * 按页码查询，只返回本页记录和是否有下一页，不查总数。
 *
 * @param records 本页记录的只读副本
 * @param hasNext 是否还有下一页
 */
public record PageSlice<T>(List<T> records, boolean hasNext) {

    public PageSlice {
        records = Collections.unmodifiableList(new ArrayList<>(records));
    }

    /**
     * 例：{@code PageSlice<Order> slice = PageSlice.fetch(query, p -> mapper.selectList(p, wrapper));}
     * 需启用分页插件，使用稳定排序（如创建时间加唯一编号），并为多取的一行留出额度。
     *
     * @param query 必须指定有效的每页条数，调用方应根据业务限制上限
     * @param select 使用传入的 Page 查询，原样返回结果列表，每行对应一条记录
     * @throws IllegalArgumentException 每页条数未指定、非正数或为默认的不限量值
     * @throws IllegalStateException 分页上限被改写，或查询返回的条数超过限制
     */
    public static <T> PageSlice<T> fetch(PageQuery query, Function<Page<T>, List<T>> select) {
        Page<T> page = query.build();
        if (page.getSize() <= 0 || page.getSize() >= Integer.MAX_VALUE) {
            throw new IllegalArgumentException("请指定有效的每页条数");
        }
        int size = (int) page.getSize();
        Page<T> probe = new ProbePage<>(page);
        List<T> rows = select.apply(probe);
        if (probe.getSize() != size + 1 || rows.size() > size + 1) {
            throw new IllegalStateException("请检查分页插件及单页上限，需允许多查一条记录");
        }
        return new PageSlice<>(rows.subList(0, Math.min(size, rows.size())), rows.size() > size);
    }

    private static final class ProbePage<T> extends Page<T> {
        private final long offset;

        ProbePage(Page<T> page) {
            super(page.getCurrent(), page.getSize() + 1, false);
            addOrder(page.orders());
            // 只增加 LIMIT。按新条数计算 OFFSET 会从第二页开始漏行。
            offset = page.offset();
        }

        @Override
        public long offset() {
            return offset;
        }
    }
}
