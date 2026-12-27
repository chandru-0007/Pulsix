package com.pulsix.app;

/**
 * Supported press patterns for each headphone button.
 */
public enum PressGesture {
    SINGLE("single", "Single press"),
    DOUBLE("double", "Double press"),
    TRIPLE("triple", "Triple press"),
    LONG("long", "Long press");

    private final String keySuffix;
    private final String label;

    PressGesture(String keySuffix, String label) {
        this.keySuffix = keySuffix;
        this.label = label;
    }

    public String getKeySuffix() {
        return keySuffix;
    }

    public String getLabel() {
        return label;
    }
}

