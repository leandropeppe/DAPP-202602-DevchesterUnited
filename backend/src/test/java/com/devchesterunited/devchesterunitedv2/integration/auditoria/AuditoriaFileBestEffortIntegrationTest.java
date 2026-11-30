package com.devchesterunited.devchesterunitedv2.integration.auditoria;

import static org.assertj.core.api.Assertions.assertThatCode;

import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaEventWriter;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaEvento;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.CorrelacionContext;
import com.devchesterunited.devchesterunitedv2.unit.auditoria.AuditoriaLogbackTestSupport;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditoriaFileBestEffortIntegrationTest {
    @TempDir Path directory;

    @AfterEach
    void restore() {
        CorrelacionContext.clear();
        AuditoriaLogbackTestSupport.restore(
                (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory());
    }

    @Test
    void unavailableFileDoesNotEscapeWriterOrBreakAuditContract() throws Exception {
        AuditoriaLogbackTestSupport.configure(directory);
        AuditoriaLogbackTestSupport.auditLogger().getAppender("AUDIT_FILE").stop();
        CorrelacionContext context = CorrelacionContext.installHttp("best-effort");
        AuditoriaEvento event = AuditoriaEvento.start("market.sale", Instant.now(), context);

        assertThatCode(() -> new AuditoriaEventWriter().write(event)).doesNotThrowAnyException();
    }
}
