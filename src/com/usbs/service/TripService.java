package com.usbs.service;

import com.usbs.db.Database;
import com.usbs.model.Seat;
import com.usbs.model.SeatClass;
import com.usbs.model.TransportMode;
import com.usbs.model.Trip;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/** Trip search, seat maps and trip creation. */
public class TripService {

    static final String TRIP_SELECT = """
            SELECT t.*, (SELECT COUNT(*) FROM seats s WHERE s.trip_id=t.id AND s.booking_id IS NULL) AS free
            FROM trips t""";

    private final Database db;
    private final Clock clock;

    public TripService(Database db, Clock clock) {
        this.db = db;
        this.clock = clock;
    }

    /** Upcoming, non-cancelled trips. Every filter is optional (null or blank). */
    public List<Trip> search(TransportMode mode, String source, String destination, LocalDate date) {
        StringBuilder sql = new StringBuilder(TRIP_SELECT + " WHERE t.cancelled=FALSE AND t.departure>?");
        List<Object> args = new ArrayList<>();
        args.add(LocalDateTime.now(clock));
        if (mode != null) { sql.append(" AND t.mode=?"); args.add(mode); }
        if (source != null && !source.isBlank()) {
            sql.append(" AND LOWER(t.source)=LOWER(?)"); args.add(source.trim());
        }
        if (destination != null && !destination.isBlank()) {
            sql.append(" AND LOWER(t.destination)=LOWER(?)"); args.add(destination.trim());
        }
        if (date != null) {
            sql.append(" AND t.departure>=? AND t.departure<?");
            args.add(date.atStartOfDay());
            args.add(date.plusDays(1).atStartOfDay());
        }
        sql.append(" ORDER BY t.departure, t.code");
        return db.read(c -> Database.query(c, sql.toString(), TripService::mapTrip, args.toArray()));
    }

    public List<String> cities() {
        return db.read(c -> Database.query(c,
                "SELECT source AS city FROM trips UNION SELECT destination FROM trips ORDER BY city",
                r -> r.getString(1)));
    }

    public List<Seat> seatMap(long tripId) {
        return db.read(c -> {
            Trip trip = find(c, tripId);
            return Database.query(c,
                    "SELECT * FROM seats WHERE trip_id=? ORDER BY grid_row, grid_col",
                    r -> {
                        SeatClass cls = SeatClass.valueOf(r.getString("seat_class"));
                        return new Seat(r.getString("seat_no"), cls, r.getInt("grid_row"), r.getInt("grid_col"),
                                r.getObject("booking_id") != null, cls.fareFor(trip.baseFare()));
                    }, tripId);
        });
    }

    /** Creates a trip and its seats in one transaction. */
    public long createTrip(TransportMode mode, String code, String operator, String source, String destination,
                           LocalDateTime departure, LocalDateTime arrival, BigDecimal baseFare) {
        if (mode == null) throw new BookingException("Choose bus, train or flight.");
        String tripCode = required(code, "Trip code", 12).toUpperCase();
        String op = required(operator, "Operator", 60);
        String from = required(source, "Source", 40);
        String to = required(destination, "Destination", 40);
        if (from.equalsIgnoreCase(to)) throw new BookingException("Source and destination must differ.");
        if (departure == null || !departure.isAfter(LocalDateTime.now(clock)))
            throw new BookingException("Departure must be in the future.");
        if (arrival == null || !arrival.isAfter(departure))
            throw new BookingException("Arrival must be after departure.");
        if (baseFare == null || baseFare.signum() <= 0 || baseFare.compareTo(new BigDecimal("100000")) > 0)
            throw new BookingException("Fare must be above 0 and at most 100000.");

        return db.transaction(c -> {
            if (!Database.query(c, "SELECT 1 FROM trips WHERE code=? AND departure=?", r -> 1,
                    tripCode, departure).isEmpty())
                throw new BookingException("That trip code already runs at this time.");
            long id = Database.insert(c, """
                    INSERT INTO trips(mode,code,operator,source,destination,departure,arrival,base_fare)
                    VALUES(?,?,?,?,?,?,?,?)""",
                    mode, tripCode, op, from, to, departure, arrival, baseFare);
            for (var s : ModePolicy.of(mode).layout()) {
                Database.update(c, "INSERT INTO seats(trip_id,seat_no,seat_class,grid_row,grid_col) VALUES(?,?,?,?,?)",
                        id, s.seatNo(), s.seatClass(), s.row(), s.column());
            }
            return id;
        });
    }

    private static String required(String value, String label, int max) {
        if (value == null || value.isBlank() || value.trim().length() > max)
            throw new BookingException(label + " is required (up to " + max + " characters).");
        return value.trim();
    }

    static Trip find(Connection c, long tripId) throws SQLException {
        var rows = Database.query(c, TRIP_SELECT + " WHERE t.id=?", TripService::mapTrip, tripId);
        if (rows.isEmpty()) throw new BookingException("Trip not found.");
        return rows.get(0);
    }

    static Trip mapTrip(ResultSet r) throws SQLException {
        return new Trip(r.getLong("id"), TransportMode.valueOf(r.getString("mode")), r.getString("code"),
                r.getString("operator"), r.getString("source"), r.getString("destination"),
                r.getTimestamp("departure").toLocalDateTime(), r.getTimestamp("arrival").toLocalDateTime(),
                r.getBigDecimal("base_fare"), r.getBoolean("cancelled"), r.getInt("free"));
    }
}
