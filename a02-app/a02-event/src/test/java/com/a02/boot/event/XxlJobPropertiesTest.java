package com.a02.boot.event;

import com.a02.boot.framework.xxljob.config.XxlJobAutoConfiguration;
import com.a02.boot.framework.xxljob.config.XxlJobProperties;
import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.context.properties.bind.BindException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class XxlJobPropertiesTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(XxlJobAutoConfiguration.class))
            // 保留真实的配置绑定，只推迟执行器的创建，避免测试监听端口或向调度中心注册。
            .withInitializer(context -> context.addBeanFactoryPostProcessor(factory -> {
                for (String name : factory.getBeanNamesForType(XxlJobSpringExecutor.class, false, false)) {
                    factory.getBeanDefinition(name).setLazyInit(true);
                }
            }));

    @Test
    void keepsDefaultsWhenOmitted() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            XxlJobProperties props = context.getBean(XxlJobProperties.class);
            assertThat(props.getExecutorPort()).isEqualTo(9999);
            assertThat(props.getExecutorLogRetentionDays()).isEqualTo(30);
        });
    }

    @Test
    void bindsExplicitNumbers() {
        runner.withPropertyValues("a02.xxl.job.executor.port=10000",
                "a02.xxl.job.executor.log-retention-days=14").run(context -> {
            XxlJobProperties props = context.getBean(XxlJobProperties.class);
            assertThat(props.getExecutorPort()).isEqualTo(10000);
            assertThat(props.getExecutorLogRetentionDays()).isEqualTo(14);
        });
    }

    @ParameterizedTest
    @CsvSource({"port,1000O", "log-retention-days,14d", "log-retention-days,2147483648"})
    void identifiesMalformedSetting(String field, String value) {
        String key = "a02.xxl.job.executor." + field;
        runner.withPropertyValues("a02.xxl.job.enabled=true", key + "=" + value).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure())
                    .isInstanceOf(ConfigurationPropertiesBindException.class)
                    .cause().isInstanceOfSatisfying(BindException.class, ex -> {
                        assertThat(ex.getName().toString()).isEqualTo(key);
                        assertThat(ex.getProperty().getValue()).isEqualTo(value);
                    });
        });
    }

    @Test
    void ignoresUnusedSettingsWhenDisabled() {
        runner.withPropertyValues("a02.xxl.job.enabled=false", "a02.xxl.job.executor.port=1000O",
                "a02.xxl.job.executor.log-retention-days=14d").run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(context).doesNotHaveBean(XxlJobProperties.class);
            assertThat(context).doesNotHaveBean(XxlJobSpringExecutor.class);
        });
    }
}
