package com.devchesterunited.devchesterunitedv2.unit.auditoria;

import ch.qos.logback.classic.BasicConfigurator;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.joran.JoranConfigurator;
import ch.qos.logback.core.joran.spi.JoranException;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaErrorCodeResolver;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaEventWriter;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.AuditoriaEvento;
import com.devchesterunited.devchesterunitedv2.configuration.auditoria.CorrelacionContext;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import org.slf4j.LoggerFactory;

public final class AuditoriaLogbackTestSupport {
    private AuditoriaLogbackTestSupport() { }

    public static LoggerContext configure(Path directory) throws JoranException {
        LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
        context.reset();
        context.putProperty("AUDIT_LOG_DIR", directory.toString());
        JoranConfigurator configurator = new JoranConfigurator();
        configurator.setContext(context);
        URL resource = AuditoriaLogbackTestSupport.class.getClassLoader().getResource("logback-spring.xml");
        if (resource == null) throw new IllegalStateException("logback-spring.xml not found");
        configurator.doConfigure(resource);
        return context;
    }

    public static void restore(LoggerContext context) {
        context.reset();
        // Never leave an intentionally invalid temporary path in the shared Logback context.
        context.putProperty("AUDIT_LOG_DIR", "build/test-auditoria-logs");
        new BasicConfigurator().configure(context);
        CorrelacionContext.clear();
    }

    public static void writeHttpEvent() {
        CorrelacionContext context = CorrelacionContext.installHttp("test-external");
        AuditoriaEventWriter writer = new AuditoriaEventWriter();
        writer.write(AuditoriaEvento.start("market.sale", Instant.now(), context));
        writer.write(AuditoriaEvento.end("market.sale", AuditoriaEvento.Result.SUCCESS, 3,
                Instant.now(), context, null));
    }

    public static String activeFile(Path directory) throws IOException {
        return Files.readString(directory.resolve("auditoria.log"), StandardCharsets.UTF_8);
    }

    public static Logger auditLogger() {
        return (Logger) LoggerFactory.getLogger(AuditoriaEventWriter.class);
    }
}
