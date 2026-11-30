package com.devchesterunited.devchesterunitedv2.integration.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaEventWriter;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaEvento;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.CorrelacionContext;
import com.devchesterunited.devchesterunitedv2.unit.auditoria.AuditoriaLogbackTestSupport;
import java.nio.file.Path;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.MDC;

class AuditoriaLogSeparationSecurityTest {
    @TempDir Path directory;

    @BeforeEach
    void configure() throws Exception {
        AuditoriaLogbackTestSupport.configure(directory);
    }

    @AfterEach
    void restore() {
        MDC.clear();
        CorrelacionContext.clear();
        AuditoriaLogbackTestSupport.restore(
                (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory());
    }

    @Test
    void fileContainsOnlyAllowlistedAuditEventsAndNoSensitiveMdcValues() throws Exception {
        MDC.put("Authorization", "Bearer secret-jwt");
        MDC.put("password", "plain-password");
        MDC.put("business.payload", "personal-data");

        CorrelacionContext context = CorrelacionContext.installHttp("external.safe");
        new AuditoriaEventWriter().write(AuditoriaEvento.start("market.purchase", Instant.now(), context));

        String content = AuditoriaLogbackTestSupport.activeFile(directory);
        assertThat(content).contains("AUDIT_OPERATION").contains("operation=market.purchase");
        assertThat(content).doesNotContain("Authorization", "secret-jwt", "password", "plain-password",
                "business.payload", "personal-data");
        assertThat(content.lines()).allMatch(line -> line.contains(" - audit_event "));
    }
}
