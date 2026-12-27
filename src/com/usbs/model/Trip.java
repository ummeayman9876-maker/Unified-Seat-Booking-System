package com.usbs.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** One scheduled journey of a bus, train or flight. */
public record Trip(long id, TransportMode mode, String code, String operator,
                   String source, String destination,
                   LocalDateTime departure, LocalDateTime arrival,
                   BigDecimal baseFare, boolean cancelled, int availableSeats) { }
