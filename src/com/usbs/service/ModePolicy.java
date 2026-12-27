package com.usbs.service;

import com.usbs.model.SeatClass;
import com.usbs.model.TransportMode;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/**
 * Everything that differs between bus, train and flight: the seat layout and the
 * refund rule. The rest of the system is shared. (Strategy pattern.)
 * The refund percentages are sample business rules, not those of any real operator.
 */
public interface ModePolicy {

    /** A seat position; column numbers skip a value to leave an aisle. */
    record SeatSpec(String seatNo, SeatClass seatClass, int row, int column) { }

    List<SeatSpec> layout();

    /** Percentage of the fare returned when cancelling this long before departure. */
    int refundPercent(Duration beforeDeparture);

    String refundRule();

    static ModePolicy of(TransportMode mode) {
        return switch (mode) {
            case BUS -> new Bus();
            case TRAIN -> new Train();
            case FLIGHT -> new Flight();
        };
    }

    /** 40 seats, 2 + 2; the first two rows are premium. */
    final class Bus implements ModePolicy {
        @Override public List<SeatSpec> layout() {
            List<SeatSpec> seats = new ArrayList<>();
            int[] columns = {0, 1, 3, 4};
            for (int row = 1; row <= 10; row++) {
                for (int i = 0; i < 4; i++) {
                    seats.add(new SeatSpec(row + "" + "ABCD".charAt(i),
                            row <= 2 ? SeatClass.PREMIUM : SeatClass.STANDARD, row - 1, columns[i]));
                }
            }
            return seats;
        }

        @Override public int refundPercent(Duration d) {
            if (d.compareTo(Duration.ofHours(24)) >= 0) return 90;
            if (d.compareTo(Duration.ofHours(6)) >= 0) return 50;
            return 0;
        }

        @Override public String refundRule() {
            return "90% up to 24 h before departure, 50% up to 6 h, then none";
        }
    }

    /** One AC coach (A1, 24 berths) and one sleeper coach (S1, 48 berths). */
    final class Train implements ModePolicy {
        @Override public List<SeatSpec> layout() {
            List<SeatSpec> seats = new ArrayList<>();
            addCoach(seats, "A1", SeatClass.AC, 24, 0);
            addCoach(seats, "S1", SeatClass.SLEEPER, 48, 6);
            return seats;
        }

        private void addCoach(List<SeatSpec> seats, String coach, SeatClass cls, int count, int firstRow) {
            int[] columns = {0, 1, 3, 4};
            for (int n = 0; n < count; n++) {
                seats.add(new SeatSpec(coach + "-" + (n + 1), cls, firstRow + n / 4, columns[n % 4]));
            }
        }

        @Override public int refundPercent(Duration d) {
            if (d.compareTo(Duration.ofHours(48)) >= 0) return 90;
            if (d.compareTo(Duration.ofHours(12)) >= 0) return 75;
            if (d.compareTo(Duration.ofHours(4)) >= 0) return 50;
            return 0;
        }

        @Override public String refundRule() {
            return "90% up to 48 h before departure, 75% up to 12 h, 50% up to 4 h, then none";
        }
    }

    /** Rows 1-3 business (2 + 2), rows 4-20 economy (3 + 3). */
    final class Flight implements ModePolicy {
        @Override public List<SeatSpec> layout() {
            List<SeatSpec> seats = new ArrayList<>();
            for (int row = 1; row <= 20; row++) {
                boolean business = row <= 3;
                String letters = business ? "ACDF" : "ABCDEF";
                int[] columns = business ? new int[]{0, 2, 4, 6} : new int[]{0, 1, 2, 4, 5, 6};
                for (int i = 0; i < letters.length(); i++) {
                    seats.add(new SeatSpec(row + "" + letters.charAt(i),
                            business ? SeatClass.BUSINESS : SeatClass.ECONOMY, row - 1, columns[i]));
                }
            }
            return seats;
        }

        @Override public int refundPercent(Duration d) {
            if (d.compareTo(Duration.ofHours(72)) >= 0) return 80;
            if (d.compareTo(Duration.ofHours(24)) >= 0) return 50;
            return 0;
        }

        @Override public String refundRule() {
            return "80% up to 72 h before departure, 50% up to 24 h, then none";
        }
    }
}
