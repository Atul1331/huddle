package com.huddle.service;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

class RoomCodesTest {

    @Test
    void codesAreSixUnambiguousCharacters() {
        for (int i = 0; i < 1000; i++) {
            assertTrue(RoomCodes.generate().matches("[A-HJKMNP-Z2-9]{6}"));
        }
    }
}