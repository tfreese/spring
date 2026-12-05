package de.spring.ai.simple;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * @author Thomas Freese
 * @since 17.07.2026
 */
@SpringBootApplication
public final class AiApplication {
    static void main(final String[] args) {
        SpringApplication.run(AiApplication.class, args);
    }

    private AiApplication() {
        super();
    }
}
