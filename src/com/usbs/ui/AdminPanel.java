package com.usbs.ui;

import com.usbs.model.TransportMode;
import com.usbs.model.Trip;
import com.usbs.model.User;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Add trips, cancel trips and see revenue by transport mode. */
class AdminPanel extends JPanel {

    private static final DateTimeFormatter INPUT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private final Services services;
    private final User admin;
    private final Runnable onChange;
    private final DefaultTableModel trips = Ui.model("Type", "Code", "Route", "Departure", "Seats left");
    private final DefaultTableModel revenue = Ui.model("Type", "Confirmed", "Cancelled", "Seats sold", "Net revenue");
    private final JTable tripTable = Ui.table(trips);
    private List<Trip> shown = List.of();

    AdminPanel(Services services, User admin, Runnable onChange) {
        super(new BorderLayout());
        this.services = services;
        this.admin = admin;
        this.onChange = onChange;

        JPanel report = new JPanel(new BorderLayout());
        report.setBorder(BorderFactory.createTitledBorder("Revenue by transport type"));
        report.add(new JScrollPane(Ui.table(revenue)));
        report.setPreferredSize(new Dimension(100, 150));

        add(report, BorderLayout.NORTH);
        add(new JScrollPane(tripTable), BorderLayout.CENTER);
        add(Ui.row(Ui.button("Add trip", this::addTrip), Ui.button("Cancel selected trip", this::cancelTrip),
                Ui.button("Refresh", this::refresh)), BorderLayout.SOUTH);
        refresh();
    }

    void refresh() {
        Ui.run(this, () -> services.trips().search(null, null, null, null), found -> {
            shown = found;
            trips.setRowCount(0);
            for (Trip t : found) {
                trips.addRow(new Object[]{t.mode(), t.code(), t.source() + " - " + t.destination(),
                        t.departure().format(Ui.WHEN), t.availableSeats()});
            }
        });
        Ui.run(this, () -> services.bookings().revenueReport(admin), rows -> {
            revenue.setRowCount(0);
            for (var r : rows) {
                revenue.addRow(new Object[]{r.mode(), r.confirmed(), r.cancelled(), r.seatsSold(),
                        Ui.money(r.netRevenue())});
            }
        });
    }

    private void addTrip() {
        JComboBox<TransportMode> mode = new JComboBox<>(TransportMode.values());
        JTextField code = new JTextField(), operator = new JTextField(), from = new JTextField(),
                to = new JTextField(), departs = new JTextField(), arrives = new JTextField(),
                fare = new JTextField();
        Object[] form = {"Type", mode, "Trip code", code, "Operator", operator, "From", from, "To", to,
                "Departure (yyyy-mm-dd hh:mm)", departs, "Arrival (yyyy-mm-dd hh:mm)", arrives,
                "Base fare (Rs.)", fare};
        if (JOptionPane.showConfirmDialog(this, form, "Add trip",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        try {
            services.trips().createTrip((TransportMode) mode.getSelectedItem(), code.getText(), operator.getText(),
                    from.getText(), to.getText(), LocalDateTime.parse(departs.getText().trim(), INPUT),
                    LocalDateTime.parse(arrives.getText().trim(), INPUT), new BigDecimal(fare.getText().trim()));
            refresh();
            onChange.run();
        } catch (DateTimeParseException e) {
            Ui.info(this, "Enter dates as yyyy-mm-dd hh:mm.");
        } catch (NumberFormatException e) {
            Ui.info(this, "Enter the fare as a number.");
        } catch (RuntimeException e) {
            Ui.error(this, e);
        }
    }

    private void cancelTrip() {
        int row = tripTable.getSelectedRow();
        if (row < 0) {
            Ui.info(this, "Select a trip first.");
            return;
        }
        Trip t = shown.get(row);
        if (!Ui.confirm(this, "Cancel " + t.code() + " on " + t.departure().format(Ui.WHEN)
                + "?\nAll its bookings will be refunded in full.")) return;
        Ui.run(this, () -> services.bookings().cancelTrip(admin, t.id()), count -> {
            Ui.info(this, "Trip cancelled. Bookings refunded: " + count);
            refresh();
            onChange.run();
        });
    }
}
