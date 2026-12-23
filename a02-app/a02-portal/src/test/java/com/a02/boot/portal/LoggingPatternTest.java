package com.a02.boot.portal;

import ch.qos.logback.classic.LoggerContext;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.logging.LoggingInitializationContext;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.env.MockEnvironment;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class LoggingPatternTest {

    @ParameterizedTest
    @ValueSource(strings = {"default", "console", "file", "prod"})
    void usesTheConfiguredPatternForEachDestination(String mode, @TempDir Path dir) throws Exception {
        // Boot 会重置全局 LoggerContext。在子进程中加载实际的 starter 配置，避免影响其他测试。
        Path output = dir.resolve("console.txt");
        Process process = new ProcessBuilder(
                Path.of(System.getProperty("java.home"), "bin", "java").toString(),
                "-DLOG_ROOT=" + dir, "-Dfile.encoding=UTF-8",
                "-cp", System.getProperty("java.class.path"), LoggingPatternTest.class.getName(), mode)
                .redirectErrorStream(true).redirectOutput(output.toFile()).start();
        try {
            assertThat(process.waitFor(30, TimeUnit.SECONDS)).isTrue();
            String console = Files.readString(output);
            assertThat(process.exitValue()).as(console).isZero();
            assertThat(console).contains(expected(mode, "console"));
            for (String name : new String[]{"log_info.log", "log_error.log"}) {
                assertThat(Files.readString(dir.resolve("sample").resolve(name))).contains(expected(mode, "file"));
            }
        } finally {
            process.destroyForcibly();
        }
    }

    private static String expected(String mode, String destination) {
        if ("prod".equals(mode)) {
            return "[a02-test] WARN  sample.orders - check";
        }
        return mode.equals(destination) ? destination + "|check" : "[a02-test]";
    }

    public static void main(String[] args) throws Exception {
        var env = new MockEnvironment().withProperty("spring.application.name", "sample");
        String mode = args[0];
        if ("prod".equals(mode)) {
            var yaml = new YamlPropertySourceLoader().load("prod", new ClassPathResource("application-prod.yml"));
            yaml.forEach(env.getPropertySources()::addLast);
        } else if (!"default".equals(mode)) {
            env.setProperty("logging.pattern." + mode, mode + "|%msg%n");
        }

        var system = LoggingSystem.get(LoggingPatternTest.class.getClassLoader());
        system.beforeInitialize();
        system.getSystemProperties(env).apply();
        system.initialize(new LoggingInitializationContext(env), "classpath:logback-spring.xml", null);
        try {
            MDC.put("traceId", "a02-test");
            LoggerFactory.getLogger("sample.orders").warn("check");
        } finally {
            MDC.clear();
            // 停止异步 appender，确保两个文件都已写出。
            ((LoggerContext) LoggerFactory.getILoggerFactory()).stop();
            system.cleanUp();
        }
    }
}
