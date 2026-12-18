package com.a02.boot.framework.mybatisplus.model;

import com.a02.boot.framework.mybatisplus.config.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import lombok.Data;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CursorSliceTest {

    private SqlSession session;
    private ItemMapper mapper;
    private PaginationInnerInterceptor pagination;

    @BeforeEach
    void open() throws SQLException {
        var source = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:;QUERY_STATISTICS=TRUE", "sa", "");
        var config = new MybatisConfiguration(new Environment("test", new JdbcTransactionFactory(), source));
        MybatisPlusInterceptor chain = new MybatisPlusAutoConfiguration().mybatisPlusInterceptor();
        pagination = (PaginationInnerInterceptor) chain.getInterceptors().stream()
                .filter(PaginationInnerInterceptor.class::isInstance).findFirst().orElseThrow();
        config.addInterceptor(chain);
        config.addMapper(ItemMapper.class);
        session = new MybatisSqlSessionFactoryBuilder().build(config).openSession(true);
        try (var sql = session.getConnection().createStatement()) {
            sql.execute("CREATE TABLE item (id INT PRIMARY KEY, category VARCHAR(8), deleted INT)");
            sql.execute("INSERT INTO item VALUES (2,'A',0),(7,'B',0),(8,'B',1),(12,'C',0),(19,'A',0)");
        }
        mapper = session.getMapper(ItemMapper.class);
    }

    @AfterEach
    void close() {
        session.close();
    }

    @Test
    void deletingAnExportedRowDoesNotSkipTheNextOne() {
        var first = CursorSlice.fetch(mapper, Item::getId, null, 2, null);
        assertEquals(List.of(2, 7), ids(first.records()));
        assertEquals(7, first.nextCursor());
        assertEquals(1, mapper.deleteById(2));

        var offset = mapper.selectPage(new PageQuery(2, 2).<Item>build(),
                Wrappers.<Item>lambdaQuery().orderByAsc(Item::getId));
        assertEquals(List.of(19), ids(offset.getRecords()));
        var second = CursorSlice.fetch(mapper, Item::getId, first.nextCursor(), 2, null);
        assertEquals(List.of(12, 19), ids(second.records()));
        assertNull(second.nextCursor());
    }

    @Test
    void groupsAlternativesBeforeApplyingCursorAndPreservesLogicalDeletion() {
        var slice = CursorSlice.fetch(mapper, Item::getId, 2, 5,
                q -> q.eq(Item::getCategory, "A").or().eq(Item::getCategory, "B"));
        assertEquals(List.of(7, 19), ids(slice.records()));
        assertNull(slice.nextCursor());
    }

    @Test
    void optionalFilterCanBeEmptyAndDoesNotAddACountQuery() throws SQLException {
        var slice = CursorSlice.fetch(mapper, Item::getId, null, 1,
                q -> q.eq(false, Item::getCategory, "A"));
        assertEquals(List.of(2), ids(slice.records()));
        assertEquals(2, slice.nextCursor());
        try (var sql = session.getConnection().createStatement();
             var stats = sql.executeQuery("SELECT SQL_STATEMENT FROM INFORMATION_SCHEMA.QUERY_STATISTICS "
                     + "WHERE UPPER(SQL_STATEMENT) LIKE 'SELECT%FROM ITEM %'")) {
            int queries = 0;
            while (stats.next()) {
                String statement = stats.getString(1).toUpperCase(java.util.Locale.ROOT);
                assertTrue(statement.contains("LIMIT") || statement.contains("FETCH"));
                queries++;
            }
            assertEquals(1, queries);
        }
    }

    @Test
    void emptyResultDoesNotWrapToFirstPage() {
        var slice = CursorSlice.fetch(mapper, Item::getId, 19, 1, null);
        assertTrue(slice.records().isEmpty());
        assertNull(slice.nextCursor());
    }

    @Test
    void rejectsTruncatedProbeInsteadOfReportingEndOfData() {
        pagination.setMaxLimit(2L);
        assertThrows(IllegalStateException.class, () -> CursorSlice.fetch(mapper, Item::getId, null, 2, null));
    }

    @Test
    void rejectsUnboundedOrOverflowingSizes() {
        for (int size : new int[]{-1, 0, Integer.MAX_VALUE}) {
            assertThrows(IllegalArgumentException.class,
                    () -> CursorSlice.fetch(mapper, Item::getId, null, size, null));
        }
    }

    private List<Integer> ids(List<Item> records) {
        return records.stream().map(Item::getId).toList();
    }

    @Data
    @TableName("item")
    static class Item {
        @TableId
        private Integer id;
        private String category;
        @TableLogic
        private Integer deleted;
    }

    interface ItemMapper extends BaseMapper<Item> {
    }
}
