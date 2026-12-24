package com.a02.boot.framework.mybatisplus.handler;

import com.a02.boot.framework.common.entity.BaseEntity;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.Test;
import org.springframework.core.OverridingClassLoader;

import static org.junit.jupiter.api.Assertions.*;

class InjectionMetaObjectHandlerTest {

    @Test
    void insertWithoutSaStarterFillsBothOperatorsAndTimestamps() throws Exception {
        BaseEntity row = new BaseEntity() {};
        withoutSaStarter().insertFill(SystemMetaObject.forObject(row));

        assertEquals("system", row.getCreateBy());
        assertEquals("system", row.getUpdateBy());
        assertNotNull(row.getCreateTime());
        assertEquals(row.getCreateTime(), row.getUpdateTime());
    }

    @Test
    void updateWithoutSaStarterKeepsCreatorAndReplacesLastOperator() throws Exception {
        BaseEntity row = new BaseEntity() {};
        row.setCreateBy("import");
        row.setUpdateBy("previous");
        withoutSaStarter().updateFill(SystemMetaObject.forObject(row));

        assertEquals("import", row.getCreateBy());
        assertEquals("system", row.getUpdateBy());
        assertNotNull(row.getUpdateTime());
    }

    // 模拟应用排除 a02-spring-boot-starter-sa-token，仅重新加载被测处理器。
    private static MetaObjectHandler withoutSaStarter() throws ReflectiveOperationException {
        String handler = InjectionMetaObjectHandler.class.getName();
        ClassLoader loader = new OverridingClassLoader(InjectionMetaObjectHandlerTest.class.getClassLoader()) {
            @Override
            protected boolean isEligibleForOverriding(String name) {
                return name.equals(handler);
            }

            @Override
            public Class<?> loadClass(String name) throws ClassNotFoundException {
                if (name.startsWith("com.a02.boot.framework.sa.")) {
                    throw new ClassNotFoundException(name);
                }
                return super.loadClass(name);
            }
        };
        return (MetaObjectHandler) loader.loadClass(handler).getConstructor().newInstance();
    }
}
