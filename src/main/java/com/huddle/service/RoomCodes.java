package com.huddle.service;

import java.security.SecureRandom;

public final class RoomCodes {

    // No 0/O or 1/I/L, which are easy to confuse
    static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";
    static final int LENGTH = 6;

    private static final SecureRandom RANDOM = new SecureRandom();

    private RoomCodes() {
    }

    public static String generate() {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(RANDOM.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}