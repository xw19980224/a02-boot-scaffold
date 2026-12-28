package com.a02.boot.framework.mybatisplus;

import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.mybatisplus.config.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisSqlSessionFactoryBuilder;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.datasource.unpooled.UnpooledDataSource;
import org.apache.ibatis.exceptions.PersistenceException;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.session.LocalCacheScope;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.*;

class VersionedUpdatesTest {
    @TableName("note")
    static class Note extends BaseEntity {
        @TableId
        public Long id;
        public String title;
    }

    interface Notes extends BaseMapper<Note> {}

    private SqlSession session;
    private Notes notes;

    @BeforeEach
    void open() throws Exception {
        var db = new UnpooledDataSource("org.h2.Driver", "jdbc:h2:mem:;MODE=MySQL", "sa", "");
        var config = new MybatisConfiguration(new Environment("test", new JdbcTransactionFactory(), db));
        config.setLocalCacheScope(LocalCacheScope.STATEMENT); // 两次读取得到独立副本
        config.addInterceptor(new MybatisPlusAutoConfiguration().mybatisPlusInterceptor());
        config.addMapper(Notes.class);
        session = new MybatisSqlSessionFactoryBuilder().build(config).openSession(true);
        notes = session.getMapper(Notes.class);
        try (Statement sql = session.getConnection().createStatement()) {
            sql.execute("""
                    CREATE TABLE note(id BIGINT PRIMARY KEY, title VARCHAR(8) NOT NULL,
                    create_by VARCHAR(20), create_time TIMESTAMP, update_by VARCHAR(20),
                    update_time TIMESTAMP, is_deleted INT DEFAULT 0, version INT NOT NULL)
                    """);
            sql.execute("INSERT INTO note(id, title, version) VALUES (1, 'initial', 7)");
        }
    }

    @AfterEach
    void close() {
        if (session != null) session.close();
    }

    @Test
    void retryingTheSameStaleObjectCannotOverwriteTheFirstEdit() {
        Note a = notes.selectById(1L);
        Note b = notes.selectById(1L);
        assertNotSame(a, b);
        a.title = "first";
        b.title = "stale";
        assertEquals(1, VersionedUpdates.updateById(notes, a));
        assertEquals(8, a.getVersion());
        assertEquals(0, VersionedUpdates.updateById(notes, b));
        assertEquals(7, b.getVersion());
        assertEquals(0, VersionedUpdates.updateById(notes, b));
        Note saved = notes.selectById(1L);
        assertEquals("first", saved.title);
        assertEquals(8, saved.getVersion());
    }

    @Test
    void missingVersionDoesNotBecomeAnUnconditionalWrite() {
        Note b = notes.selectById(1L);
        b.title = "stale";
        b.setVersion(null);
        assertThrows(IllegalArgumentException.class, () -> VersionedUpdates.updateById(notes, b));
        assertEquals("initial", notes.selectById(1L).title);
    }

    @Test
    void failedStatementDoesNotAdvanceTheInputVersion() {
        Note a = notes.selectById(1L);
        a.title = "too long for the column";
        assertThrows(PersistenceException.class, () -> VersionedUpdates.updateById(notes, a));
        assertEquals(7, a.getVersion());
        assertEquals("initial", notes.selectById(1L).title);
    }
}
