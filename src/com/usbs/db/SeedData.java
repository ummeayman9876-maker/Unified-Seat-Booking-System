package com.usbs.db;

import com.usbs.model.TransportMode;
import com.usbs.model.User;
import com.usbs.service.AuthService;
import com.usbs.service.TripService;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;

/** Demo accounts and fictional trips, loaded only into an empty database. */
public final class SeedData {

    private SeedData() { }

    public static void loadIfEmpty(Database db, AuthService auth, TripService trips, Clock clock) {
        long users = db.read(c -> Database.query(c, "SELECT COUNT(*) FROM users", r -> r.getLong(1)).get(0));
        if (users > 0) return;

        auth.register("admin", "admin123", "System Administrator", User.Role.ADMIN);
        auth.register("demo", "demo1234", "Demo Customer", User.Role.CUSTOMER);

        LocalDate today = LocalDate.now(clock);
        for (int day = 1; day <= 14; day++) {
            LocalDate d = today.plusDays(day);
            add(trips, TransportMode.BUS, "BS101", "GreenLine Travels", "Bengaluru", "Chennai", d, "22:00", 390, "650");
            add(trips, TransportMode.BUS, "BS205", "Coastal Express", "Bengaluru", "Mysuru", d, "07:30", 195, "320");
            add(trips, TransportMode.TRAIN, "TR12608", "Southern Demo Rail", "Bengaluru", "Chennai", d, "06:15", 345, "380");
            add(trips, TransportMode.TRAIN, "TR16536", "Southern Demo Rail", "Mysuru", "Hubballi", d, "20:40", 540, "420");
            add(trips, TransportMode.FLIGHT, "SK301", "SkyDemo Air", "Bengaluru", "Delhi", d, "09:10", 165, "5200");
            add(trips, TransportMode.FLIGHT, "SK452", "SkyDemo Air", "Bengaluru", "Chennai", d, "17:45", 65, "2400");
        }
    }

    private static void add(TripService trips, TransportMode mode, String code, String operator,
                            String from, String to, LocalDate date, String time, int minutes, String fare) {
        var departure = date.atTime(LocalTime.parse(time));
        trips.createTrip(mode, code, operator, from, to, departure,
                departure.plusMinutes(minutes), new BigDecimal(fare));
    }
}
