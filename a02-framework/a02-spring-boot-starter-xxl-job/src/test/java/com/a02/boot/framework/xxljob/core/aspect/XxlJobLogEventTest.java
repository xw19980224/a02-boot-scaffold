package com.a02.boot.framework.xxljob.core.aspect;

import com.a02.boot.framework.xxljob.config.XxlJobAutoConfiguration;
import com.a02.boot.framework.xxljob.core.domain.JobLog;
import com.xxl.job.core.context.XxlJobContext;
import com.xxl.job.core.context.XxlJobHelper;
import com.xxl.job.core.executor.impl.XxlJobSpringExecutor;
import com.xxl.job.core.handler.annotation.XxlJob;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.MDC;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.aop.AopAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.ApplicationContext;
import org.springframework.context.event.EventListener;

import java.util.ArrayList;
import java.util.List;

import static com.a02.boot.framework.common.constants.CommonConstants.TRACE_ID;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

class XxlJobLogEventTest {

    private static final String ENABLED = "a02.xxl.job.publish-log-event=true";
    private final XxlJobContext previous = XxlJobContext.getXxlJobContext();
    private final String caller = MDC.get(TRACE_ID);
    private final XxlJobContext jobContext = new XxlJobContext(7L, "batch-7", null, 0, 1);
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(AopAutoConfiguration.class, XxlJobAutoConfiguration.class))
            .withBean(XxlJobSpringExecutor.class, OfflineExecutor::new)
            .withBean(Sample.class)
            .withBean(Recorder.class);

    @BeforeEach
    void start() {
        XxlJobContext.setXxlJobContext(jobContext);
        MDC.put(TRACE_ID, "caller");
    }

    @AfterEach
    void restore() {
        XxlJobContext.setXxlJobContext(previous);
        if (caller == null) {
            MDC.remove(TRACE_ID);
        } else {
            MDC.put(TRACE_ID, caller);
        }
    }

    @Test
    void staysSilentByDefault() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(XxlJobLogAspect.class);
            assertThat(context.getBean(Sample.class).run(200)).isEqualTo("done");
            assertThat(context.getBean(Recorder.class).logs).isEmpty();
        });
    }

    @Test
    void recordsOneFinalLogPerCallBeforeRestoringTheTrace() {
        runner.withPropertyValues(ENABLED).run(context -> {
            Sample job = context.getBean(Sample.class);
            Recorder recorder = context.getBean(Recorder.class);
            job.run(200);
            job.run(200);

            assertThat(recorder.logs).hasSize(2);
            assertThat(recorder.logs).extracting(JobLog::getUniqueId).doesNotHaveDuplicates();
            assertThat(recorder.logs).extracting(JobLog::getTraceId)
                    .doesNotHaveDuplicates().containsExactlyElementsOf(recorder.traces);
            assertThat(recorder.logs).allSatisfy(log -> {
                assertThat(log.getTraceId()).isNotBlank().isNotEqualTo("caller");
                assertThat(log.getJobName()).isEqualTo("inventory");
                assertThat(log.getJobParam()).isEqualTo("batch-7");
                assertThat(log.isFlag()).isTrue();
                assertThat(log.getStartTime()).isNotNull();
                assertThat(log.getEndTime()).isNotNull();
                assertThat(log.getResult()).isEqualTo("\"done\"");
                assertThat(log.getErrorMsg()).isNull();
            });
            assertThat(MDC.get(TRACE_ID)).isEqualTo("caller");
        });
    }

    @ParameterizedTest
    @ValueSource(ints = {XxlJobContext.HANDLE_CODE_FAIL, XxlJobContext.HANDLE_CODE_TIMEOUT})
    void normalReturnCanStillCarryAFailedStatus(int code) {
        runner.withPropertyValues(ENABLED).run(context -> {
            assertThat(context.getBean(Sample.class).run(code)).isEqualTo("done");
            assertThat(jobContext.getHandleCode()).isEqualTo(code);
            assertThat(context.getBean(Recorder.class).logs).singleElement().satisfies(log -> {
                assertThat(log.isFlag()).isFalse();
                assertThat(log.getErrorMsg()).isEqualTo(jobContext.getHandleMsg()).isNotBlank();
                assertThat(log.getResult()).isNull();
                assertThat(log.getEndTime()).isNotNull();
            });
        });
    }

    @Test
    void listenerFailurePreservesTheJobResultOrOriginalException() {
        runner.withPropertyValues(ENABLED).run(context -> {
            Recorder recorder = context.getBean(Recorder.class);
            recorder.fail = true;
            Sample job = context.getBean(Sample.class);
            assertThat(job.run(200)).isEqualTo("done");
            assertThat(MDC.get(TRACE_ID)).isEqualTo("caller");

            IllegalArgumentException cause = new IllegalArgumentException("bad batch");
            assertThat(assertThrows(IllegalArgumentException.class, () -> job.raise(cause))).isSameAs(cause);
            assertThat(MDC.get(TRACE_ID)).isEqualTo("caller");
            assertThat(recorder.logs).extracting(JobLog::isFlag).containsExactly(true, false);
            assertThat(recorder.logs.get(1).getErrorMsg()).contains("bad batch");
        });
    }

    static class Sample {
        @XxlJob("inventory")
        public String run(int code) {
            if (code == XxlJobContext.HANDLE_CODE_FAIL) {
                XxlJobHelper.handleFail("partial");
            } else if (code == XxlJobContext.HANDLE_CODE_TIMEOUT) {
                XxlJobHelper.handleTimeout("deadline");
            }
            return "done";
        }

        @XxlJob("raising")
        public void raise(IllegalArgumentException cause) {
            throw cause;
        }
    }

    static class Recorder {
        final List<JobLog> logs = new ArrayList<>();
        final List<String> traces = new ArrayList<>();
        boolean fail;

        @EventListener
        public void receive(JobLog log) {
            logs.add(log);
            traces.add(MDC.get(TRACE_ID));
            if (fail) {
                throw new IllegalStateException("listener unavailable");
            }
        }
    }

    // 使用真实的 Spring 自动配置和切面，不启动调度线程或注册到调度中心。
    static class OfflineExecutor extends XxlJobSpringExecutor {
        @Override public void setApplicationContext(ApplicationContext context) {}
        @Override public void afterSingletonsInstantiated() {}
        @Override public void destroy() {}
    }
}
