package com.a02.boot.admin;

import com.a02.boot.framework.common.domain.LoginUser;
import com.a02.boot.framework.common.entity.BaseEntity;
import com.a02.boot.framework.mybatisplus.handler.InjectionMetaObjectHandler;
import com.a02.boot.framework.sa.helper.LoginHelper;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(MockitoExtension.class)
class InjectionMetaObjectHandlerTest {

    private static final LocalDateTime CREATED = LocalDateTime.of(2020, 4, 8, 9, 30);
    private static final LocalDateTime EDITED = CREATED.plusDays(1);

    private final InjectionMetaObjectHandler handler = new InjectionMetaObjectHandler();
    private final RecordEntity entity = new RecordEntity();

    @Mock
    private MockedStatic<LoginHelper> login;

    @Test
    void insertWithoutLoginUsesOneTimestampAndSystemOperator() {
        LocalDateTime before = LocalDateTime.now();
        handler.insertFill(SystemMetaObject.forObject(entity));

        assertThat(entity.getCreateTime()).isBetween(before, LocalDateTime.now());
        assertThat(entity.getUpdateTime()).isEqualTo(entity.getCreateTime());
        assertThat(entity.getCreateBy()).isEqualTo("system");
        assertThat(entity.getUpdateBy()).isEqualTo("system");
    }

    @Test
    void insertOfHistoricalRecordUsesOriginalTimeAndCurrentOperatorForMissingFields() {
        entity.setCreateTime(CREATED);
        entity.setCreateBy("author");
        LoginUser user = new LoginUser();
        user.setUserId(42L);
        login.when(LoginHelper::getLoginUser).thenReturn(user);

        handler.insertFill(SystemMetaObject.forObject(entity));

        assertThat(entity.getCreateTime()).isEqualTo(CREATED);
        assertThat(entity.getCreateBy()).isEqualTo("author");
        assertThat(entity.getUpdateTime()).isEqualTo(CREATED);
        assertThat(entity.getUpdateBy()).isEqualTo("42");
    }

    @Test
    void insertKeepsExplicitUpdateMetadata() {
        entity.setUpdateTime(EDITED);
        entity.setUpdateBy("editor");

        handler.insertFill(SystemMetaObject.forObject(entity));

        assertThat(entity.getCreateTime()).isNotNull();
        assertThat(entity.getCreateBy()).isEqualTo("system");
        assertThat(entity.getUpdateTime()).isEqualTo(EDITED);
        assertThat(entity.getUpdateBy()).isEqualTo("editor");
    }

    @ParameterizedTest
    @CsvSource({
            "42, alice, 42",
            ", alice, alice",
            ", '   ', system",
            ", , system"
    })
    void updateReplacesOnlyUpdateMetadata(Long id, String username, String operator) {
        LoginUser user = new LoginUser();
        user.setUserId(id);
        user.setUsername(username);
        login.when(LoginHelper::getLoginUser).thenReturn(user);
        entity.setCreateTime(CREATED);
        entity.setCreateBy("author");
        entity.setUpdateTime(EDITED);
        entity.setUpdateBy("editor");

        LocalDateTime before = LocalDateTime.now();
        handler.updateFill(SystemMetaObject.forObject(entity));

        assertThat(entity.getCreateTime()).isEqualTo(CREATED);
        assertThat(entity.getCreateBy()).isEqualTo("author");
        assertThat(entity.getUpdateTime()).isBetween(before, LocalDateTime.now());
        assertThat(entity.getUpdateBy()).isEqualTo(operator);
    }

    @Test
    void updateFallsBackToSystemWhenLoginContextIsUnavailable() {
        login.when(LoginHelper::getLoginUser).thenThrow(new IllegalStateException("no context"));

        handler.updateFill(SystemMetaObject.forObject(entity));

        assertThat(entity.getUpdateBy()).isEqualTo("system");
        assertThat(entity.getCreateTime()).isNull();
        assertThat(entity.getCreateBy()).isNull();
    }

    @Test
    void ignoresNullAndNonEntityParameters() {
        Map<String, Object> parameters = new HashMap<>();
        parameters.put("createBy", "author");
        var metaObject = SystemMetaObject.forObject(parameters);

        handler.insertFill(null);
        handler.updateFill(null);
        handler.insertFill(metaObject);
        handler.updateFill(metaObject);

        assertThat(parameters).containsOnlyKeys("createBy").containsEntry("createBy", "author");
        login.verifyNoInteractions();
    }

    private static class RecordEntity extends BaseEntity {
    }
}
