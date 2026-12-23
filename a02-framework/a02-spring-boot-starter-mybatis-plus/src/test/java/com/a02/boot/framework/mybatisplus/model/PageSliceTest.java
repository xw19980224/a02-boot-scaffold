package com.a02.boot.framework.mybatisplus.model;

import com.a02.boot.framework.core.exception.BizException;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PageSliceTest {

    @Test
    void keepsTheOffsetAndOrderingWhenLookingOneRowAhead() {
        var query = new PageQuery(2, 2, "createdAt,id", "desc,asc");
        var rows = new ArrayList<>(List.of(3, 4, 5));
        var slice = PageSlice.<Integer>fetch(query, page -> {
            assertEquals(2, page.getCurrent());
            assertEquals(2, page.offset());
            assertEquals(3, page.getSize());
            assertFalse(page.searchCount());
            assertEquals(List.of("created_at", "id"), page.orders().stream().map(OrderItem::getColumn).toList());
            assertFalse(page.orders().get(0).isAsc());
            assertTrue(page.orders().get(1).isAsc());
            return rows;
        });

        assertTrue(slice.hasNext());
        assertEquals(List.of(3, 4, 5), rows);
        rows.clear();
        assertEquals(List.of(3, 4), slice.records());
        assertEquals(2, query.getPageSize());
        assertTrue(query.build().searchCount());
    }

    @Test
    void fullLastPagePartialAndEmptyHaveNoNextPage() {
        var query = new PageQuery(0, 2);
        for (var rows : List.of(List.of(1, 2), List.of(1), List.<Integer>of())) {
            var slice = PageSlice.<Integer>fetch(query, page -> {
                assertEquals(1, page.getCurrent());
                assertEquals(0, page.offset());
                return rows;
            });
            assertFalse(slice.hasNext());
            assertEquals(rows, slice.records());
        }
    }

    @Test
    void rejectsMissingOrUnboundedSizesAndKeepsSortValidation() {
        for (Integer size : new Integer[]{null, 0, -1, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                    () -> PageSlice.fetch(new PageQuery(2, size), page -> fail("不应查询")));
        }
        assertThrows(BizException.class,
                () -> PageSlice.fetch(new PageQuery(2, 2, "id", "invalid"), page -> fail("不应查询")));
    }

    @Test
    void aClampedProbeCannotBeMistakenForTheLastPage() {
        assertThrows(IllegalStateException.class, () -> PageSlice.fetch(new PageQuery(2, 2), page -> {
            page.setSize(2);
            return List.of(3, 4);
        }));
    }
}
