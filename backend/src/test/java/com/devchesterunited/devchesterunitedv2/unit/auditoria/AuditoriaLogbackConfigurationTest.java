package com.devchesterunited.devchesterunitedv2.unit.auditoria;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class AuditoriaLogbackConfigurationTest {
    @Test
    void configuresDedicatedLoggerAndDailyRollingFileWithoutChangingRootConsole() throws Exception {
        URI location = getClass().getClassLoader().getResource("logback-spring.xml").toURI();
        String xml = Files.readString(Path.of(location), StandardCharsets.UTF_8);

        assertThat(xml).contains("AuditoriaEventWriter");
        assertThat(xml).contains("additivity=\"false\"");
        assertThat(xml).contains("name=\"CONSOLE\"");
        assertThat(xml).contains("name=\"AUDIT_FILE\"");
        assertThat(xml).contains("TimeBasedRollingPolicy");
        assertThat(xml).contains("auditoria-%d{yyyy-MM-dd}.log");
        assertThat(xml).contains("<maxHistory>7</maxHistory>");
        assertThat(xml).contains("<root level=\"INFO\">");
        assertThat(xml).contains("<appender-ref ref=\"CONSOLE\"/>");
        assertThat(xml).doesNotContain("<appender-ref ref=\"AUDIT_FILE\"/>\n    </root>");
    }
}
