package com.usbs;

import com.usbs.db.Database;
import com.usbs.db.SeedData;
import com.usbs.model.*;
import com.usbs.service.*;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Self-contained tests (no test library needed). Each run uses a fresh in-memory database. */
public class SystemTest {

    /** A clock the tests can move, to check time-based rules. */
    static final class TestClock extends Clock {
        Instant now = Instant.parse("2027-01-10T06:00:00Z");
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId z) { return this; }
        @Override public Instant instant() { return now; }
        LocalDateTime local() { return LocalDateTime.ofInstant(now, ZoneOffset.UTC); }
    }

    static final class Env {
        final TestClock clock = new TestClock();
        final Database db = new Database("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1;LOCK_TIMEOUT=20000");
        final AuthService auth = new AuthService(db);
        final TripService trips = new TripService(db, clock);
        boolean decline = false;
        final BookingService bookings = new BookingService(db, clock, amount -> {
            if (decline) throw new BookingException("Payment declined.");
            return "TEST";
        });
        final User alice = auth.register("alice", "password1", "Alice", User.Role.CUSTOMER);
        final User bob = auth.register("bob", "password1", "Bob", User.Role.CUSTOMER);
        final User admin = auth.register("root", "password1", "Root", User.Role.ADMIN);
        private int counter;

        long trip(TransportMode mode, Duration ahead) {
            LocalDateTime departure = clock.local().plus(ahead);
            return trips.createTrip(mode, "T" + (++counter), "Test Lines", "Alpha", "Beta",
                    departure, departure.plusHours(5), new BigDecimal("1000"));
        }

        Trip get(long id) {
            return trips.search(null, null, null, null).stream().filter(t -> t.id() == id).findFirst().orElseThrow();
        }
    }

    static int passed, failed;

    static void test(String id, String name, Runnable body) {
        try {
            body.run();
            passed++;
            System.out.println("PASS " + id + " " + name);
        } catch (Throwable t) {
            failed++;
            System.out.println("FAIL " + id + " " + name + " -> " + t);
        }
    }

    static void check(boolean condition, String what) {
        if (!condition) throw new AssertionError(what);
    }

    static void equalsMoney(String expected, BigDecimal actual) {
        check(new BigDecimal(expected).compareTo(actual) == 0, "expected " + expected + " got " + actual);
    }

    static void rejects(String fragment, Runnable action) {
        try {
            action.run();
        } catch (BookingException e) {
            check(e.getMessage().contains(fragment), "unexpected message: " + e.getMessage());
            return;
        }
        throw new AssertionError("expected rejection containing: " + fragment);
    }

    static Passenger p(String seat) { return new Passenger(seat, "Test Person", 30, "Female"); }

    public static void main(String[] args) {
        test("TC01", "Login succeeds with correct password, fails with wrong one", () -> {
            Env e = new Env();
            check(e.auth.login("ALICE", "password1").id() == e.alice.id(), "login");
            rejects("Incorrect", () -> e.auth.login("alice", "nope12345"));
            rejects("Incorrect", () -> e.auth.login("nobody", "password1"));
        });
        test("TC02", "Duplicate username and short password are rejected", () -> {
            Env e = new Env();
            rejects("taken", () -> e.auth.register("alice", "password1", "A", User.Role.CUSTOMER));
            rejects("8 characters", () -> e.auth.register("carol", "short", "C", User.Role.CUSTOMER));
        });
        test("TC03", "Bus, train and flight trips get 40, 72 and 114 seats", () -> {
            Env e = new Env();
            check(e.get(e.trip(TransportMode.BUS, Duration.ofDays(5))).availableSeats() == 40, "bus");
            check(e.get(e.trip(TransportMode.TRAIN, Duration.ofDays(5))).availableSeats() == 72, "train");
            check(e.get(e.trip(TransportMode.FLIGHT, Duration.ofDays(5))).availableSeats() == 114, "flight");
        });
        test("TC04", "Search filters by mode, city and date", () -> {
            Env e = new Env();
            long bus = e.trip(TransportMode.BUS, Duration.ofDays(3));
            e.trip(TransportMode.TRAIN, Duration.ofDays(4));
            var found = e.trips.search(TransportMode.BUS, "alpha", "BETA", e.clock.local().toLocalDate().plusDays(3));
            check(found.size() == 1 && found.get(0).id() == bus, "filtered");
            check(e.trips.search(null, "Beta", null, null).isEmpty(), "reverse route");
        });
        test("TC05", "Fare follows seat class and seats become unavailable", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
            Booking b = e.bookings.book(e.alice, id, List.of(p("1A"), p("5B")));
            equalsMoney("2250.00", b.totalFare());          // 1.25 x 1000 + 1.00 x 1000
            check(b.pnr().length() == 8, "pnr");
            check(e.get(id).availableSeats() == 38, "seat count");
        });
        test("TC06", "A booked seat cannot be sold again, and nothing is part-booked", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
            e.bookings.book(e.alice, id, List.of(p("3A")));
            rejects("just been taken", () -> e.bookings.book(e.bob, id, List.of(p("3B"), p("3A"))));
            check(e.get(id).availableSeats() == 39, "3B must still be free");
            check(e.bookings.bookingsFor(e.bob).isEmpty(), "no booking row for bob");
        });
        test("TC07", "Seat limit, repeated seat, unknown seat and bad age are rejected", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
            rejects("At most 6", () -> e.bookings.book(e.alice, id,
                    List.of(p("1A"), p("1B"), p("1C"), p("1D"), p("2A"), p("2B"), p("2C"))));
            rejects("twice", () -> e.bookings.book(e.alice, id, List.of(p("1A"), p("1A"))));
            rejects("does not exist", () -> e.bookings.book(e.alice, id, List.of(p("99Z"))));
            rejects("age", () -> e.bookings.book(e.alice, id,
                    List.of(new Passenger("1A", "X", 0, "Male"))));
            check(e.get(id).availableSeats() == 40, "nothing booked");
        });
        test("TC08", "Declined payment rolls the whole booking back", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.FLIGHT, Duration.ofDays(5));
            e.decline = true;
            rejects("declined", () -> e.bookings.book(e.alice, id, List.of(p("10A"))));
            check(e.get(id).availableSeats() == 114, "seat released");
            check(e.bookings.bookingsFor(e.alice).isEmpty(), "no booking");
        });
        test("TC09", "Departed trips cannot be booked", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofHours(2));
            e.clock.now = e.clock.now.plus(Duration.ofHours(3));
            rejects("departed", () -> e.bookings.book(e.alice, id, List.of(p("1A"))));
        });
        test("TC10", "Refund percentages for each mode at the stated time limits", () -> {
            int[][] bus = {{24, 90}, {23, 50}, {6, 50}, {5, 0}};
            int[][] train = {{48, 90}, {12, 75}, {4, 50}, {3, 0}};
            int[][] flight = {{72, 80}, {24, 50}, {23, 0}};
            Map<TransportMode, int[][]> cases = Map.of(TransportMode.BUS, bus, TransportMode.TRAIN, train,
                    TransportMode.FLIGHT, flight);
            cases.forEach((mode, rows) -> {
                for (int[] row : rows) {
                    int got = ModePolicy.of(mode).refundPercent(Duration.ofHours(row[0]));
                    check(got == row[1], mode + " " + row[0] + "h gave " + got);
                }
            });
        });
        test("TC11", "Cancellation refunds, frees the seat and keeps ticket history", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.TRAIN, Duration.ofHours(20));
            Booking b = e.bookings.book(e.alice, id, List.of(p("S1-1")));
            equalsMoney("750.00", e.bookings.cancel(e.alice, b.pnr()));
            check(e.get(id).availableSeats() == 72, "seat free");
            Booking after = e.bookings.findByPnr(e.alice, b.pnr());
            check(after.status() == Booking.Status.CANCELLED && after.tickets().size() == 1, "history");
            rejects("already cancelled", () -> e.bookings.cancel(e.alice, b.pnr()));
            e.bookings.book(e.bob, id, List.of(p("S1-1")));   // the seat can be resold
        });
        test("TC12", "A customer cannot view or cancel another customer's booking", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
            Booking b = e.bookings.book(e.alice, id, List.of(p("1A")));
            rejects("not found", () -> e.bookings.findByPnr(e.bob, b.pnr()));
            rejects("not found", () -> e.bookings.cancel(e.bob, b.pnr()));
        });
        test("TC13", "Admin trip cancellation refunds every booking in full", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.FLIGHT, Duration.ofHours(2));
            Booking b = e.bookings.book(e.alice, id, List.of(p("1A")));
            rejects("Administrator", () -> e.bookings.cancelTrip(e.bob, id));
            check(e.bookings.cancelTrip(e.admin, id) == 1, "count");
            equalsMoney("2500.00", e.bookings.findByPnr(e.alice, b.pnr()).refundAmount());
            check(e.trips.search(null, null, null, null).isEmpty(), "hidden from search");
            rejects("cancelled", () -> e.bookings.book(e.bob, id, List.of(p("1C"))));
        });
        test("TC14", "Revenue report is net of refunds", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
            e.bookings.book(e.alice, id, List.of(p("5A"), p("5B")));
            Booking other = e.bookings.book(e.bob, id, List.of(p("6A")));
            e.bookings.cancel(e.bob, other.pnr());           // 90% back, 100 retained
            var r = e.bookings.revenueReport(e.admin).get(0);
            check(r.confirmed() == 1 && r.cancelled() == 1 && r.seatsSold() == 2, r.toString());
            equalsMoney("2100.00", r.netRevenue());
        });
        test("TC15", "Invalid trips are rejected", () -> {
            Env e = new Env();
            LocalDateTime d = e.clock.local().plusDays(1);
            rejects("differ", () -> e.trips.createTrip(TransportMode.BUS, "X1", "Op", "A", "a", d,
                    d.plusHours(1), BigDecimal.TEN));
            rejects("future", () -> e.trips.createTrip(TransportMode.BUS, "X1", "Op", "A", "B",
                    d.minusDays(3), d, BigDecimal.TEN));
            rejects("Arrival", () -> e.trips.createTrip(TransportMode.BUS, "X1", "Op", "A", "B", d, d, BigDecimal.TEN));
            rejects("Fare", () -> e.trips.createTrip(TransportMode.BUS, "X1", "Op", "A", "B", d,
                    d.plusHours(1), BigDecimal.ZERO));
        });
        test("TC16", "50 users racing for one seat: exactly one wins", () -> {
            for (int round = 0; round < 10; round++) {
                Env e = new Env();
                long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
                check(race(e, id, 50, i -> "7C") == 1, "exactly one winner");
                check(e.get(id).availableSeats() == 39, "one seat sold");
            }
        });
        test("TC17", "200 concurrent requests over 40 seats never oversell", () -> {
            Env e = new Env();
            long id = e.trip(TransportMode.BUS, Duration.ofDays(5));
            var seats = e.trips.seatMap(id);
            check(race(e, id, 200, i -> seats.get(i % 40).seatNo()) == 40, "40 winners");
            check(e.get(id).availableSeats() == 0, "full");
        });
        test("TC18", "Demo data loads once", () -> {
            var clock = new TestClock();
            var db = new Database("jdbc:h2:mem:seed;DB_CLOSE_DELAY=-1");
            var auth = new AuthService(db);
            var trips = new TripService(db, clock);
            SeedData.loadIfEmpty(db, auth, trips, clock);
            SeedData.loadIfEmpty(db, auth, trips, clock);
            check(trips.search(null, null, null, null).size() == 84, "14 days x 6 trips");
        });

        System.out.printf("%n%d passed, %d failed%n", passed, failed);
        System.exit(failed == 0 ? 0 : 1);
    }

    interface SeatChooser { String seat(int user); }

    /** Starts all bookings at the same instant and returns how many succeeded. */
    static int race(Env e, long tripId, int threads, SeatChooser chooser) {
        ExecutorService pool = Executors.newFixedThreadPool(50);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger won = new AtomicInteger();
        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String seat = chooser.seat(i);
            futures.add(pool.submit(() -> {
                start.await();
                try {
                    e.bookings.book(e.alice, tripId, List.of(p(seat)));
                    won.incrementAndGet();
                } catch (BookingException taken) {
                    check(taken.getMessage().contains("taken"), taken.getMessage());
                }
                return null;
            }));
        }
        start.countDown();
        try {
            for (Future<?> f : futures) f.get(60, TimeUnit.SECONDS);
        } catch (Exception ex) {
            throw new AssertionError(ex);
        } finally {
            pool.shutdownNow();
        }
        return won.get();
    }
}
