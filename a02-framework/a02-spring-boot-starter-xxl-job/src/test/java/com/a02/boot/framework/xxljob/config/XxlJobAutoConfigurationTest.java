package com.a02.boot.framework.xxljob.config;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.a02.boot.framework.xxljob.core.aspect.XxlJobLogAspect;
import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;

class XxlJobAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(XxlJobAutoConfiguration.class, AopAutoConfiguration.class));

    // 隔离执行器生命周期，测试只调用本地 Spring 代理。
    private final ApplicationContextRunner enabled = runner
            .withBean(XxlJobSpringExecutor.class, LocalExecutor::new)
            .withBean(SampleJob.class);

    @Test
    void retainsDefaultAspectNameAndLogsOnce() {
        enabled.run(context -> {
            assertThat(context).hasSingleBean(XxlJobLogAspect.class);
            assertThat(context).hasBean(XxlJobLogAspect.class.getName());
            assertOneRun(context.getBean(SampleJob.class));
        });
    }

    @Test
    void usesApplicationAspectWithoutDuplicatingTheTrace() {
        enabled.withUserConfiguration(CustomLogging.class).run(context -> {
            assertOneRun(context.getBean(SampleJob.class));
            assertThat(context).hasSingleBean(XxlJobLogAspect.class);
            assertThat(context.getBean(XxlJobLogAspect.class)).isSameAs(context.getBean("customJobLog"));
        });
    }

    @Test
    void customAspectDoesNotSuppressDefaultExecutor() {
        runner.withUserConfiguration(CustomLogging.class)
                // 只检查执行器定义，不启动调度服务。
                .withInitializer(context -> context.addBeanFactoryPostProcessor(factory ->
                        factory.getBeanDefinition("xxlJobExecutor").setLazyInit(true)))
                .run(context -> {
                    assertThat(context).hasSingleBean(XxlJobSpringExecutor.class);
                    assertThat(context.getBeanFactory().containsSingleton("xxlJobExecutor")).isFalse();
                });
    }

    @Test
    void disabledStarterContributesNeitherAspectNorExecutor() {
        runner.withPropertyValues("a02.xxl.job.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(XxlJobLogAspect.class);
            assertThat(context).doesNotHaveBean(XxlJobSpringExecutor.class);
        });
    }

    private void assertOneRun(SampleJob job) {
        Logger logger = (Logger) LoggerFactory.getLogger(XxlJobLogAspect.class);
        ListAppender<ILoggingEvent> logs = new ListAppender<>();
        logs.start();
        logger.addAppender(logs);
        try {
            assertThat(job.run()).isOne();
            assertThat(logs.list).extracting(ILoggingEvent::getMessage)
                    .filteredOn(message -> message.startsWith("[XxlJobLog] 任务开始")).hasSize(1);
            assertThat(logs.list).extracting(ILoggingEvent::getMessage)
                    .filteredOn(message -> message.startsWith("[XxlJobLog] 任务完成")).hasSize(1);
        } finally {
            logger.detachAppender(logs);
            logs.stop();
        }
    }

    @Configuration(proxyBeanMethods = false)
    static class CustomLogging {
        @Bean
        XxlJobLogAspect customJobLog() {
            return new XxlJobLogAspect();
        }
    }

    static class SampleJob {
        private int runs;

        @XxlJob("sampleJob")
        public int run() {
            return ++runs;
        }
    }

    static class LocalExecutor extends XxlJobSpringExecutor {
        @Override
        public void afterSingletonsInstantiated() {
        }

        @Override
        public void destroy() {
        }
    }
}
