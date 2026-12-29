package com.a02.boot.demo;

import com.a02.boot.framework.web.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.springframework.core.task.TaskExecutor;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.concurrent.CountDownLatch;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class TaskRejectionTest {

    @Test
    void fullExecutorReturnsServiceUnavailable() throws Exception {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(0);
        executor.initialize();
        CountDownLatch release = new CountDownLatch(1);
        try {
            // 唯一的工作线程在请求结束前不会空闲，下一次提交必定被拒绝。
            executor.submit(() -> {
                release.await();
                return null;
            });

            mvc(executor).perform(post("/exports"))
                    .andExpect(result -> assertInstanceOf(TaskRejectedException.class, result.getResolvedException()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(503))
                    .andExpect(jsonPath("$.message").value("服务不可用"))
                    .andExpect(jsonPath("$.data").isEmpty());
        } finally {
            release.countDown();
            executor.shutdown();
        }
    }

    @Test
    void runtimeFailureAfterAcceptanceStillReturnsInternalServerError() throws Exception {
        mvc(Runnable::run).perform(post("/exports"))
                .andExpect(result -> assertInstanceOf(IllegalStateException.class, result.getResolvedException()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(500))
                .andExpect(jsonPath("$.message").value("系统繁忙，请稍后再试"));
    }

    private MockMvc mvc(TaskExecutor executor) {
        return MockMvcBuilders.standaloneSetup(new ExportController(executor))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @RestController
    class ExportController {
        private final TaskExecutor executor;

        ExportController(TaskExecutor executor) {
            this.executor = executor;
        }

        @PostMapping("/exports")
        void export() {
            executor.execute(() -> {
                throw new IllegalStateException("export failed");
            });
        }
    }
}
