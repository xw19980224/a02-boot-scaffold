package com.a02.boot.admin;

import com.a02.boot.framework.mybatisplus.config.MybatisPlusAutoConfiguration;
import com.a02.boot.framework.mybatisplus.handler.InjectionMetaObjectHandler;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.toolkit.GlobalConfigUtils;
import org.apache.ibatis.reflection.MetaObject;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

class MybatisPlusHandlerTest {

    // 只初始化 SqlSessionFactory，不连接数据库。
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(MybatisPlusAutoConfiguration.class,
                    com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration.class))
            .withBean(DataSource.class, DriverManagerDataSource::new);

    @Test
    void usesDefaultHandlerWhenApplicationProvidesNone() {
        runner.run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(MetaObjectHandler.class);
            var handler = context.getBean(MetaObjectHandler.class);
            assertThat(handler).isInstanceOf(InjectionMetaObjectHandler.class);
            var factory = context.getBean(SqlSessionFactory.class);
            assertThat(GlobalConfigUtils.getMetaObjectHandler(factory.getConfiguration())).containsSame(handler);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"metaObjectHandler", "customAuditHandler"})
    void usesApplicationHandlerRegardlessOfBeanName(String name) {
        var custom = new CustomHandler();
        runner.withBean(name, CustomHandler.class, () -> custom).run(context -> {
            assertThat(context).hasNotFailed().hasSingleBean(MetaObjectHandler.class);
            assertThat(context.getBean(MetaObjectHandler.class)).isSameAs(custom);
            var factory = context.getBean(SqlSessionFactory.class);
            assertThat(GlobalConfigUtils.getMetaObjectHandler(factory.getConfiguration())).containsSame(custom);
        });
    }

    private static class CustomHandler implements MetaObjectHandler {
        @Override
        public void insertFill(MetaObject metaObject) {
        }

        @Override
        public void updateFill(MetaObject metaObject) {
        }
    }
}
