package com.a02.boot.admin;

import com.a02.boot.framework.common.entity.BaseEntity;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.toolkit.Constants;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class BaseEntityUpdateTest {

    private final MybatisConfiguration configuration = new MybatisConfiguration();
    private final Note note = new Note();

    @BeforeEach
    void setUp() {
        configuration.addMapper(NoteMapper.class);
        note.setCreateBy("author");
        note.setCreateTime(LocalDateTime.of(2020, 1, 2, 3, 4));
    }

    @Test
    void insertStillIncludesCreationFields() {
        assertThat(sql("insert", note)).contains("create_by", "create_time");
    }

    @Test
    void updateByIdOmitsEvenPopulatedCreationFields() {
        assertThat(sql("updateById", Map.of(Constants.ENTITY, note)))
                .contains("title", "update_by", "update_time")
                .doesNotContain("create_by", "create_time");
    }

    @Test
    void updateWithConditionsAlsoPreservesCreationFields() {
        var filter = Wrappers.<Note>update().eq("id", note.id);
        assertThat(sql("update", Map.of(Constants.ENTITY, note, Constants.WRAPPER, filter)))
                .contains("title", "update_by", "update_time")
                .doesNotContain("create_by", "create_time");
    }

    @Test
    void explicitCorrectionOnlyUpdatesTheRequestedCreationField() {
        var correction = Wrappers.<Note>update().set("create_by", "corrected").eq("id", note.id);
        assertThat(sql("update", Map.of(Constants.ENTITY, note, Constants.WRAPPER, correction)))
                .containsOnlyOnce("create_by")
                .doesNotContain("create_time");
    }

    private String sql(String method, Object params) {
        return configuration.getMappedStatement(NoteMapper.class.getName() + "." + method)
                .getBoundSql(params).getSql();
    }

    interface NoteMapper extends BaseMapper<Note> {
    }

    static class Note extends BaseEntity {
        @TableId
        private Long id = 1L;
        private String title = "edited";
    }
}
