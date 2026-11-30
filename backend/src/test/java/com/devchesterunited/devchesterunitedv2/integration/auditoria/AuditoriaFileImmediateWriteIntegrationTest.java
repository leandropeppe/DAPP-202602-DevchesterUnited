package com.devchesterunited.devchesterunitedv2.integration.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import com.devchesterunited.devchesterunitedv2.unit.auditoria.AuditoriaLogbackTestSupport;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditoriaFileImmediateWriteIntegrationTest {
    @TempDir Path directory;

    @BeforeEach
    void configure() throws Exception {
        AuditoriaLogbackTestSupport.configure(directory);
    }

    @AfterEach
    void restore() {
        AuditoriaLogbackTestSupport.restore(
                (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory());
    }

    @Test
    void writesStartAndEndToActiveFileImmediately() throws Exception {
        AuditoriaLogbackTestSupport.writeHttpEvent();

        Path active = directory.resolve("auditoria.log");
        assertThat(Files.exists(active)).isTrue();
        String content = AuditoriaLogbackTestSupport.activeFile(directory);
        assertThat(content).contains(" - audit_event eventName=AUDIT_OPERATION");
        assertThat(content).contains("stage=START");
        assertThat(content).contains("stage=END");
        assertThat(content).contains("operation=market.sale");
        assertThat(content).contains("requestCorrelationId=");
        assertThat(content.split("\\R")).hasSize(2);
    }
}
