package com.ishant.requestlogging;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.assertj.core.api.Assertions.assertThat;

/** Loads only the "dev" configuration files and checks the logger levels. */
@SpringJUnitConfig(classes = DevLoggingConfigTest.EmptyConfig.class,
                   initializers = ConfigDataApplicationContextInitializer.class)
@ActiveProfiles("dev")
class DevLoggingConfigTest {

    @Configuration
    static class EmptyConfig {
    }

    @Autowired
    private Environment env;

    @Test
    void devIsChattyPerPackage() {
        assertThat(env.getProperty("logging.level.root")).isEqualTo("INFO");
        assertThat(env.getProperty("logging.level.com.ishant.requestlogging")).isEqualTo("DEBUG");
        assertThat(env.getProperty("logging.level.com.ishant.requestlogging.service")).isEqualTo("DEBUG");
        assertThat(env.getProperty("logging.level.org.springframework.web")).isEqualTo("DEBUG");
        assertThat(env.getProperty("logging.level.org.hibernate.SQL")).isEqualTo("DEBUG");
    }

    @Test
    void devLogsToConsoleOnly() {
        assertThat(env.getProperty("logging.file.name")).isNull();
    }
}
