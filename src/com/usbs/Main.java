package com.usbs;

import com.usbs.db.Database;
import com.usbs.db.SeedData;
import com.usbs.service.AuthService;
import com.usbs.service.BookingService;
import com.usbs.service.PaymentGateway;
import com.usbs.service.TripService;
import com.usbs.ui.LoginFrame;
import com.usbs.ui.Services;
import com.usbs.ui.Ui;

import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import java.time.Clock;

public class Main {
    public static void main(String[] args) {
        // Override with -Dusbs.db.url=... to use another database location.
        String url = System.getProperty("usbs.db.url", "jdbc:h2:file:./data/usbs;AUTO_SERVER=TRUE");
        SwingUtilities.invokeLater(() -> {
            Ui.installTheme();
            try {
                Clock clock = Clock.systemDefaultZone();
                Database db = new Database(url);
                var auth = new AuthService(db);
                var trips = new TripService(db, clock);
                var bookings = new BookingService(db, clock, PaymentGateway.simulated());
                SeedData.loadIfEmpty(db, auth, trips, clock);
                new LoginFrame(new Services(auth, trips, bookings)).setVisible(true);
            } catch (RuntimeException e) {
                JOptionPane.showMessageDialog(null, "Could not start: " + e.getMessage(),
                        "Unified Seat Booking System", JOptionPane.ERROR_MESSAGE);
            }
        });
    }
}
