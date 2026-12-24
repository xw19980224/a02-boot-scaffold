package com.a02.boot.admin;

import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.mybatisplus.handler.InjectionMetaObjectHandler;
import com.a02.boot.framework.sa.helper.LoginHelper;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mockStatic;

class AuditLookupTest {

    private final InjectionMetaObjectHandler handler = new InjectionMetaObjectHandler();

    @Test
    void skipsLoginLookupButStillFillsMissingTimes() {
        try (var login = mockStatic(LoginHelper.class)) {
            BaseEntity row = new BaseEntity() {};
            row.setCreateBy("author");
            row.setUpdateBy("editor");

            handler.insertFill(SystemMetaObject.forObject(row));

            assertNotNull(row.getCreateTime());
            assertEquals(row.getCreateTime(), row.getUpdateTime());
            assertEquals("author", row.getCreateBy());
            assertEquals("editor", row.getUpdateBy());
            login.verifyNoInteractions();
        }
    }

    @ParameterizedTest
    @CsvSource({ "author,,author,42", ",editor,42,editor", ",,42,42" })
    void resolvesOperatorOnceWhenNeeded(String creator, String editor, String expectedCreator, String expectedEditor) {
        try (var login = mockStatic(LoginHelper.class)) {
            LoginUser user = new LoginUser();
            user.setUserId(42L);
            login.when(LoginHelper::getLoginUser).thenReturn(user);
            BaseEntity row = new BaseEntity() {};
            row.setCreateTime(LocalDateTime.of(2020, 1, 2, 3, 4));
            row.setCreateBy(creator);
            row.setUpdateBy(editor);

            handler.insertFill(SystemMetaObject.forObject(row));

            assertEquals(row.getCreateTime(), row.getUpdateTime());
            assertEquals(expectedCreator, row.getCreateBy());
            assertEquals(expectedEditor, row.getUpdateBy());
            login.verify(LoginHelper::getLoginUser);
        }
    }
}
