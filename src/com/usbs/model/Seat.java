package com.usbs.model;

import java.math.BigDecimal;

/** A seat on a particular trip, with its position in the seat map. */
public record Seat(String seatNo, SeatClass seatClass, int row, int column,
                   boolean booked, BigDecimal fare) { }
