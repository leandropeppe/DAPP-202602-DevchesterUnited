package com.devchesterunited.devchesterunitedv2.integration.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.core.rolling.RollingFileAppender;
import ch.qos.logback.core.rolling.TimeBasedRollingPolicy;
import com.devchesterunited.devchesterunitedv2.unit.auditoria.AuditoriaLogbackTestSupport;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditoriaLogRotationRetentionTest {
    @TempDir Path directory;

    @AfterEach
    void restore() {
        AuditoriaLogbackTestSupport.restore(
                (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory());
    }

    @Test
    void configuresDailyRotationAndSevenDayRetentionInIsolatedDirectory() throws Exception {
        AuditoriaLogbackTestSupport.configure(directory);
        AuditoriaLogbackTestSupport.writeHttpEvent();

        @SuppressWarnings("unchecked")
        RollingFileAppender<?> appender = (RollingFileAppender<?>) AuditoriaLogbackTestSupport.auditLogger()
                .getAppender("AUDIT_FILE");
        TimeBasedRollingPolicy<?> policy = (TimeBasedRollingPolicy<?>) appender.getRollingPolicy();
        assertThat(policy.getTimeBasedFileNamingAndTriggeringPolicy().getCurrentPeriodsFileNameWithoutCompressionSuffix())
                .endsWith("auditoria-" + java.time.LocalDate.now() + ".log");
        String xml = readConfiguration();
        assertThat(policy.getMaxHistory()).isEqualTo(7);
        assertThat(xml).contains("TimeBasedRollingPolicy")
                .contains("auditoria-%d{yyyy-MM-dd}.log");
        assertThat(Files.list(directory).map(Path::getFileName).map(Path::toString).toList())
                .contains("auditoria.log");
        assertThat(Path.of(appender.getFile())).isEqualTo(directory.resolve("auditoria.log"));
    }

    private static String readConfiguration() throws IOException {
        try (var stream = AuditoriaLogRotationRetentionTest.class.getClassLoader()
                .getResourceAsStream("logback-spring.xml")) {
            if (stream == null) throw new IOException("logback-spring.xml not found");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
