package com.usbs.service;

import com.usbs.db.Database;
import com.usbs.model.Booking;
import com.usbs.model.Passenger;
import com.usbs.model.SeatClass;
import com.usbs.model.TransportMode;
import com.usbs.model.Trip;
import com.usbs.model.User;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Booking and cancellation. Every change runs in one transaction that first locks the
 * trip row, so two users can never be given the same seat.
 */
public class BookingService {

    public static final int MAX_SEATS = 6;
    private static final String PNR_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    /** Totals for one transport mode, for the admin report. */
    public record Revenue(TransportMode mode, int confirmed, int cancelled, int seatsSold, BigDecimal netRevenue) { }

    private final Database db;
    private final Clock clock;
    private final PaymentGateway payments;
    private final SecureRandom random = new SecureRandom();

    public BookingService(Database db, Clock clock, PaymentGateway payments) {
        this.db = db;
        this.clock = clock;
        this.payments = payments;
    }

    /** Books all the requested seats or none of them. */
    public Booking book(User user, long tripId, List<Passenger> passengers) {
        validate(passengers);
        long id = db.transaction(c -> {
            Trip trip = lockTrip(c, tripId);
            LocalDateTime now = LocalDateTime.now(clock);
            if (trip.cancelled()) throw new BookingException("This trip has been cancelled.");
            if (!trip.departure().isAfter(now)) throw new BookingException("This trip has already departed.");

            List<SeatClass> classes = new ArrayList<>();
            BigDecimal total = BigDecimal.ZERO;
            for (Passenger p : passengers) {
                var rows = Database.query(c, "SELECT seat_class FROM seats WHERE trip_id=? AND seat_no=?",
                        r -> SeatClass.valueOf(r.getString(1)), tripId, p.seatNo());
                if (rows.isEmpty()) throw new BookingException("Seat " + p.seatNo() + " does not exist.");
                classes.add(rows.get(0));
                total = total.add(rows.get(0).fareFor(trip.baseFare()));
            }

            // The reference is a placeholder until the charge succeeds.
            long bookingId = Database.insert(c, """
                    INSERT INTO bookings(pnr,user_id,trip_id,status,total_fare,payment_ref,created_at)
                    VALUES(?,?,?,'CONFIRMED',?,'PENDING',?)""", newPnr(), user.id(), tripId, total, now);

            for (int i = 0; i < passengers.size(); i++) {
                Passenger p = passengers.get(i);
                int claimed = Database.update(c,
                        "UPDATE seats SET booking_id=? WHERE trip_id=? AND seat_no=? AND booking_id IS NULL",
                        bookingId, tripId, p.seatNo());
                if (claimed != 1)
                    throw new BookingException("Seat " + p.seatNo() + " has just been taken. Choose another.");
                Database.update(c, "INSERT INTO tickets VALUES(?,?,?,?,?,?,?)", bookingId, p.seatNo(),
                        classes.get(i), p.name().trim(), p.age(), p.gender(), classes.get(i).fareFor(trip.baseFare()));
            }

            // A declined charge throws, which rolls the whole booking back.
            Database.update(c, "UPDATE bookings SET payment_ref=? WHERE id=?", payments.charge(total), bookingId);
            return bookingId;
        });
        return db.read(c -> load(c, "b.id=?", id).get(0));
    }

    /** What the user would get back if they cancelled now. */
    public BigDecimal refundQuote(Booking booking) {
        Duration left = Duration.between(LocalDateTime.now(clock), booking.trip().departure());
        int percent = ModePolicy.of(booking.trip().mode()).refundPercent(left);
        return booking.totalFare().multiply(BigDecimal.valueOf(percent))
                .divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP);
    }

    /** Cancels a booking (owner or admin) and returns the refund amount. */
    public BigDecimal cancel(User user, String pnr) {
        return db.transaction(c -> {
            Booking found = require(c, user, pnr);
            lockTrip(c, found.trip().id());
            Booking booking = require(c, user, pnr);   // re-read now that the trip is locked
            if (booking.status() == Booking.Status.CANCELLED)
                throw new BookingException("This booking is already cancelled.");
            if (!booking.trip().departure().isAfter(LocalDateTime.now(clock)))
                throw new BookingException("A departed trip cannot be cancelled.");
            BigDecimal refund = refundQuote(booking);
            release(c, booking.id(), refund);
            return refund;
        });
    }

    /** Admin: cancels a whole trip and refunds every confirmed booking in full. */
    public int cancelTrip(User admin, long tripId) {
        requireAdmin(admin);
        return db.transaction(c -> {
            Trip trip = lockTrip(c, tripId);
            if (trip.cancelled()) throw new BookingException("This trip is already cancelled.");
            if (!trip.departure().isAfter(LocalDateTime.now(clock)))
                throw new BookingException("A departed trip cannot be cancelled.");
            Database.update(c, "UPDATE trips SET cancelled=TRUE WHERE id=?", tripId);
            var active = load(c, "b.trip_id=? AND b.status='CONFIRMED'", tripId);
            for (Booking b : active) release(c, b.id(), b.totalFare());
            return active.size();
        });
    }

    public List<Booking> bookingsFor(User user) {
        return db.read(c -> load(c, "b.user_id=?", user.id()));
    }

    public Booking findByPnr(User user, String pnr) {
        return db.read(c -> require(c, user, pnr));
    }

    public List<Revenue> revenueReport(User admin) {
        requireAdmin(admin);
        return db.read(c -> Database.query(c, """
                SELECT t.mode,
                  SUM(CASE WHEN b.status='CONFIRMED' THEN 1 ELSE 0 END),
                  SUM(CASE WHEN b.status='CANCELLED' THEN 1 ELSE 0 END),
                  SUM(CASE WHEN b.status='CONFIRMED'
                      THEN (SELECT COUNT(*) FROM tickets k WHERE k.booking_id=b.id) ELSE 0 END),
                  SUM(b.total_fare - b.refund_amount)
                FROM bookings b JOIN trips t ON t.id=b.trip_id
                GROUP BY t.mode ORDER BY t.mode""",
                r -> new Revenue(TransportMode.valueOf(r.getString(1)), r.getInt(2), r.getInt(3),
                        r.getInt(4), r.getBigDecimal(5))));
    }

    private void validate(List<Passenger> passengers) {
        if (passengers == null || passengers.isEmpty()) throw new BookingException("Select at least one seat.");
        if (passengers.size() > MAX_SEATS)
            throw new BookingException("At most " + MAX_SEATS + " seats per booking.");
        Set<String> seats = new HashSet<>();
        for (Passenger p : passengers) {
            if (p.name() == null || p.name().isBlank() || p.name().trim().length() > 80)
                throw new BookingException("Enter a name for seat " + p.seatNo() + ".");
            if (p.age() < 1 || p.age() > 120)
                throw new BookingException("Enter an age from 1 to 120 for seat " + p.seatNo() + ".");
            if (p.gender() == null || !List.of("Female", "Male", "Other").contains(p.gender()))
                throw new BookingException("Select a gender for seat " + p.seatNo() + ".");
            if (!seats.add(p.seatNo())) throw new BookingException("Seat " + p.seatNo() + " is listed twice.");
        }
    }

    private static void requireAdmin(User user) {
        if (!user.isAdmin()) throw new BookingException("Administrator access is required.");
    }

    private static Trip lockTrip(Connection c, long tripId) throws SQLException {
        if (Database.query(c, "SELECT id FROM trips WHERE id=? FOR UPDATE", r -> 1, tripId).isEmpty())
            throw new BookingException("Trip not found.");
        return TripService.find(c, tripId);
    }

    private void release(Connection c, long bookingId, BigDecimal refund) throws SQLException {
        Database.update(c, "UPDATE bookings SET status='CANCELLED', refund_amount=?, cancelled_at=? WHERE id=?",
                refund, LocalDateTime.now(clock), bookingId);
        Database.update(c, "UPDATE seats SET booking_id=NULL WHERE booking_id=?", bookingId);
    }

    private Booking require(Connection c, User user, String pnr) throws SQLException {
        var rows = load(c, "b.pnr=?", pnr == null ? "" : pnr.trim().toUpperCase());
        // Same message for "missing" and "not yours", so PNRs cannot be probed.
        if (rows.isEmpty() || (!user.isAdmin() && !rows.get(0).username().equals(user.username())))
            throw new BookingException("Booking not found.");
        return rows.get(0);
    }

    private List<Booking> load(Connection c, String where, Object arg) throws SQLException {
        record Row(long id, String pnr, String username, long tripId, Booking.Status status,
                   BigDecimal total, BigDecimal refund, String ref, Timestamp created) { }
        var rows = Database.query(c,
                "SELECT b.*, u.username FROM bookings b JOIN users u ON u.id=b.user_id WHERE " + where
                        + " ORDER BY b.id DESC",
                r -> new Row(r.getLong("id"), r.getString("pnr"), r.getString("username"), r.getLong("trip_id"),
                        Booking.Status.valueOf(r.getString("status")), r.getBigDecimal("total_fare"),
                        r.getBigDecimal("refund_amount"), r.getString("payment_ref"), r.getTimestamp("created_at")),
                arg);
        List<Booking> result = new ArrayList<>();
        for (Row row : rows) {
            var tickets = Database.query(c, "SELECT * FROM tickets WHERE booking_id=? ORDER BY seat_no",
                    r -> new Booking.Ticket(r.getString("seat_no"), SeatClass.valueOf(r.getString("seat_class")),
                            r.getString("passenger_name"), r.getInt("age"), r.getString("gender"),
                            r.getBigDecimal("fare")), row.id());
            result.add(new Booking(row.id(), row.pnr(), row.username(), TripService.find(c, row.tripId()),
                    row.status(), row.total(), row.refund(), row.ref(), row.created().toLocalDateTime(), tickets));
        }
        return result;
    }

    private String newPnr() {
        StringBuilder pnr = new StringBuilder(8);
        for (int i = 0; i < 8; i++) pnr.append(PNR_ALPHABET.charAt(random.nextInt(PNR_ALPHABET.length())));
        return pnr.toString();
    }
}
