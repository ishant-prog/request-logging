package com.ishant.requestlogging;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;

/** Loads only the "prod" configuration files and checks log levels and the rotation policy. */
@SpringJUnitConfig(classes = ProdLoggingConfigTest.EmptyConfig.class,
                   initializers = ConfigDataApplicationContextInitializer.class)
@ActiveProfiles("prod")
class ProdLoggingConfigTest {

    @Configuration
    static class EmptyConfig {
    }

    @Autowired
    private Environment env;

    @Test
    void prodIsQuietPerPackage() {
        assertThat(env.getProperty("logging.level.root")).isEqualTo("WARN");
        assertThat(env.getProperty("logging.level.com.ishant.requestlogging")).isEqualTo("INFO");
        assertThat(env.getProperty("logging.level.org.springframework")).isEqualTo("WARN");
        assertThat(env.getProperty("logging.level.org.hibernate")).isEqualTo("WARN");
    }

    @Test
    void prodWritesToARotatingFile() {
        assertThat(env.getProperty("logging.file.name")).isEqualTo("logs/app.log");
        assertThat(env.getProperty("logging.logback.rollingpolicy.file-name-pattern"))
                .isEqualTo("logs/archive/app-%d{yyyy-MM-dd}.%i.log.gz");
        assertThat(env.getProperty("logging.logback.rollingpolicy.max-file-size")).isEqualTo("10MB");
        assertThat(env.getProperty("logging.logback.rollingpolicy.max-history")).isEqualTo("30");
        assertThat(env.getProperty("logging.logback.rollingpolicy.total-size-cap")).isEqualTo("1GB");
        assertThat(env.getProperty("logging.logback.rollingpolicy.clean-history-on-start")).isEqualTo("true");
    }
}
