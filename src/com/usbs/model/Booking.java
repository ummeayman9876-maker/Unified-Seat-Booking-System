package com.usbs.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record Booking(long id, String pnr, String username, Trip trip, Status status,
                      BigDecimal totalFare, BigDecimal refundAmount, String paymentRef,
                      LocalDateTime createdAt, List<Ticket> tickets) {
    public enum Status { CONFIRMED, CANCELLED }

    /** One passenger line on a booking. Kept even after cancellation. */
    public record Ticket(String seatNo, SeatClass seatClass, String name, int age,
                         String gender, BigDecimal fare) { }

    public String seatList() {
        return String.join(", ", tickets.stream().map(Ticket::seatNo).toList());
    }
}
