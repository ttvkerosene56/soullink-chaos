package com.soullink.chaos.model;

public enum OverflowStrategy {
    ADD_TO_EXISTING,
    SMALLER_SQUAD,
    SOLO;

    public static OverflowStrategy fromString(String value) {
        if (value == null) {
            return ADD_TO_EXISTING;
        }
        try {
            return OverflowStrategy.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            return ADD_TO_EXISTING;
        }
    }
}
