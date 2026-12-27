package com.usbs.model;

public enum TransportMode {
    BUS("Bus"), TRAIN("Train"), FLIGHT("Flight");

    private final String label;

    TransportMode(String label) { this.label = label; }

    @Override public String toString() { return label; }
}
