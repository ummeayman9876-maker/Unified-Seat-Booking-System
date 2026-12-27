package com.usbs.model;

/** A traveller and the seat chosen for them. */
public record Passenger(String seatNo, String name, int age, String gender) { }
