package com.devchesterunited.devchesterunitedv2.integration.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.devchesterunited.devchesterunitedv2.unit.auditoria.AuditoriaLogbackTestSupport;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AuditoriaConsoleFileParityTest {
    @TempDir Path directory;
    private ListAppender<ILoggingEvent> consoleProbe;

    @BeforeEach
    void configure() throws Exception {
        AuditoriaLogbackTestSupport.configure(directory);
        consoleProbe = new ListAppender<>();
        consoleProbe.start();
        AuditoriaLogbackTestSupport.auditLogger().addAppender(consoleProbe);
    }

    @AfterEach
    void restore() {
        AuditoriaLogbackTestSupport.auditLogger().detachAppender(consoleProbe);
        AuditoriaLogbackTestSupport.restore(
                (ch.qos.logback.classic.LoggerContext) org.slf4j.LoggerFactory.getILoggerFactory());
    }

    @Test
    void emitsEachLogicalEventOnceToConsoleAndFile() throws Exception {
        AuditoriaLogbackTestSupport.writeHttpEvent();

        List<String> consoleMessages = consoleProbe.list.stream()
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
        List<String> fileMessages = AuditoriaLogbackTestSupport.activeFile(directory).lines().toList();

        assertThat(consoleMessages).hasSize(2).allMatch(message -> message.startsWith("audit_event "));
        assertThat(fileMessages).hasSize(2);
        assertThat(fileMessages).allMatch(line -> line.contains(" - audit_event "));
        assertThat(fileMessages.get(0)).contains("stage=START");
        assertThat(fileMessages.get(1)).contains("stage=END");
    }
}
