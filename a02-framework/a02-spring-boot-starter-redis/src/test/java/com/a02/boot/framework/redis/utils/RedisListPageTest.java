package com.a02.boot.framework.redis.utils;

import com.a02.boot.framework.redis.utils.RedisUtils.ListPageRange;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RedisListPageTest {

    @Test
    void adjacentPagesHaveNoOverlap() {
        assertEquals(new ListPageRange(0, 19), ListPageRange.of(1, 20));
        assertEquals(new ListPageRange(20, 39), ListPageRange.of(2, 20));
        assertEquals(new ListPageRange(2, 2), ListPageRange.of(3, 1));
    }

    @Test
    void rejectsInvalidPageOrSize() {
        assertThrows(IllegalArgumentException.class, () -> ListPageRange.of(0, 10));
        assertThrows(IllegalArgumentException.class, () -> ListPageRange.of(-1, 10));
        assertThrows(IllegalArgumentException.class, () -> ListPageRange.of(1, 0));
        assertThrows(IllegalArgumentException.class, () -> ListPageRange.of(1, -1));
    }

    @Test
    void checksInclusiveEndBeforeNarrowing() {
        assertEquals(new ListPageRange(Integer.MAX_VALUE - 1, Integer.MAX_VALUE),
                ListPageRange.of(1_073_741_824, 2));
        assertThrows(IllegalArgumentException.class, () -> ListPageRange.of(1_073_741_825, 2));
        assertThrows(IllegalArgumentException.class, () -> ListPageRange.of(Integer.MAX_VALUE, Integer.MAX_VALUE));
    }
}
