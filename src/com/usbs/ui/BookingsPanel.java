package com.usbs.ui;

import com.usbs.model.Booking;
import com.usbs.model.User;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.util.List;

class BookingsPanel extends JPanel {

    private final Services services;
    private final User user;
    private final DefaultTableModel model = Ui.model("PNR", "Type", "Route", "Departure", "Seats",
            "Fare", "Status", "Refund");
    final JTable table = Ui.table(model);
    private List<Booking> bookings = List.of();

    BookingsPanel(Services services, User user) {
        super(new BorderLayout());
        this.services = services;
        this.user = user;
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(Ui.row(Ui.button("View ticket", this::view), Ui.button("Cancel booking", this::cancel),
                Ui.button("Refresh", this::refresh)), BorderLayout.SOUTH);
        refresh();
    }

    void refresh() {
        Ui.run(this, () -> services.bookings().bookingsFor(user), found -> {
            bookings = found;
            model.setRowCount(0);
            for (Booking b : found) {
                String status = b.trip().cancelled() ? "TRIP CANCELLED" : b.status().name();
                model.addRow(new Object[]{b.pnr(), b.trip().mode(), b.trip().source() + " - " + b.trip().destination(),
                        b.trip().departure().format(Ui.WHEN), b.seatList(), Ui.money(b.totalFare()), status,
                        b.status() == Booking.Status.CANCELLED ? Ui.money(b.refundAmount()) : ""});
            }
        });
    }

    private Booking selected() {
        int row = table.getSelectedRow();
        if (row < 0) Ui.info(this, "Select a booking first.");
        return row < 0 ? null : bookings.get(row);
    }

    static String ticketText(Booking b) {
        StringBuilder s = new StringBuilder();
        s.append("PNR          : ").append(b.pnr()).append('\n')
         .append("Status       : ").append(b.status()).append('\n')
         .append("Service      : ").append(b.trip().mode()).append(' ').append(b.trip().code())
         .append(" (").append(b.trip().operator()).append(")\n")
         .append("Route        : ").append(b.trip().source()).append(" to ").append(b.trip().destination()).append('\n')
         .append("Departure    : ").append(b.trip().departure().format(Ui.WHEN)).append('\n')
         .append("Arrival      : ").append(b.trip().arrival().format(Ui.WHEN)).append('\n')
         .append("Payment ref. : ").append(b.paymentRef()).append("\n\n");
        for (var t : b.tickets()) {
            s.append(String.format("%-7s %-22s %3d  %-7s %s%n", t.seatNo(), t.name(), t.age(), t.gender(),
                    Ui.money(t.fare())));
        }
        s.append("\nTotal paid   : ").append(Ui.money(b.totalFare()));
        return s.toString();
    }

    private void view() {
        Booking b = selected();
        if (b == null) return;
        JTextArea text = new JTextArea(ticketText(b));
        text.setEditable(false);
        text.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
        JOptionPane.showMessageDialog(this, new JScrollPane(text), "E-ticket " + b.pnr(), JOptionPane.PLAIN_MESSAGE);
    }

    private void cancel() {
        Booking b = selected();
        if (b == null) return;
        if (b.status() == Booking.Status.CANCELLED) {
            Ui.info(this, "This booking is already cancelled.");
            return;
        }
        if (!Ui.confirm(this, "Cancel booking " + b.pnr() + "?\nEstimated refund: "
                + Ui.money(services.bookings().refundQuote(b)))) return;
        Ui.run(this, () -> services.bookings().cancel(user, b.pnr()), refund -> {
            Ui.info(this, "Booking cancelled. Refund: " + Ui.money(refund));
            refresh();
        });
    }
}
