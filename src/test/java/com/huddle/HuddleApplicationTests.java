package com.huddle;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
class HuddleApplicationTests {

    @Autowired
    private Flyway flyway;

    @Test
    void migrationsAreApplied() {
        assertTrue(flyway.info().applied().length > 0);
        assertEquals(0, flyway.info().pending().length);
    }

}