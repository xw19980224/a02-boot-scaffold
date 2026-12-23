package com.a02.boot.demo;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {"logging.threshold.console=WARN", "logging.level.com.a02.boot.demo=DEBUG"})
@ExtendWith(OutputCaptureExtension.class)
class ConsoleThresholdTest {

    @Test
    void filtersOnlyConsoleOutput(CapturedOutput output) {
        var logger = LoggerFactory.getLogger(ConsoleThresholdTest.class);
        assertThat(logger.isDebugEnabled()).isTrue();
        logger.debug("probe-debug-a02");
        logger.info("probe-info-a02");
        logger.warn("probe-warn-a02");
        assertThat(output.getAll()).contains("probe-warn-a02")
                .doesNotContain("probe-info-a02", "probe-debug-a02");
    }
}
