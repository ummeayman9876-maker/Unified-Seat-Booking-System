package com.usbs.ui;

import com.usbs.model.Booking;
import com.usbs.model.Passenger;
import com.usbs.model.Seat;
import com.usbs.model.Trip;
import com.usbs.model.User;
import com.usbs.service.BookingService;
import com.usbs.service.ModePolicy;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** Seat map, running total, passenger details and payment confirmation. */
class SeatDialog extends JDialog {

    private final Services services;
    private final User user;
    private final Trip trip;
    private final JPanel map = new JPanel(new GridBagLayout());
    private final JLabel summary = new JLabel();
    final List<SeatButton> buttons = new ArrayList<>();

    SeatDialog(Window owner, Services services, User user, Trip trip) {
        super(owner, trip.mode() + " " + trip.code() + ": choose seats", ModalityType.APPLICATION_MODAL);
        this.services = services;
        this.user = user;
        this.trip = trip;

        JPanel legend = Ui.row(chip("Standard", SeatButton.FREE), chip("Premium / AC / Business", SeatButton.PREMIUM),
                chip("Selected", SeatButton.CHOSEN), chip("Booked", SeatButton.TAKEN));
        JPanel top = new JPanel(new GridLayout(0, 1));
        JLabel route = new JLabel(trip.source() + " to " + trip.destination() + "  |  "
                + trip.departure().format(Ui.WHEN) + "  |  " + trip.operator());
        route.setBorder(new EmptyBorder(8, 12, 0, 12));
        top.add(route);
        top.add(legend);

        JPanel bottom = new JPanel(new BorderLayout());
        summary.setBorder(new EmptyBorder(8, 12, 8, 12));
        JLabel rule = new JLabel("Refunds: " + ModePolicy.of(trip.mode()).refundRule());
        rule.setBorder(new EmptyBorder(0, 12, 6, 12));
        rule.setForeground(Color.GRAY);
        bottom.add(summary, BorderLayout.NORTH);
        bottom.add(rule, BorderLayout.CENTER);
        bottom.add(Ui.row(Ui.button("Enter passengers and pay", this::checkout),
                Ui.button("Close", this::dispose)), BorderLayout.SOUTH);

        JScrollPane scroll = new JScrollPane(map);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        add(top, BorderLayout.NORTH);
        add(scroll, BorderLayout.CENTER);
        add(bottom, BorderLayout.SOUTH);
        loadSeats();
        setSize(620, 640);
        setLocationRelativeTo(owner);
    }

    private static JLabel chip(String text, Color colour) {
        JLabel l = new JLabel(text, new Icon() {
            @Override public void paintIcon(Component c, Graphics g, int x, int y) {
                g.setColor(colour);
                g.fillRect(x, y, 14, 14);
                g.setColor(Color.DARK_GRAY);
                g.drawRect(x, y, 14, 14);
            }
            @Override public int getIconWidth() { return 15; }
            @Override public int getIconHeight() { return 15; }
        }, SwingConstants.LEFT);
        return l;
    }

    private void loadSeats() {
        map.removeAll();
        buttons.clear();
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(3, 3, 3, 3);
        for (Seat seat : services.trips().seatMap(trip.id())) {
            SeatButton b = new SeatButton(seat);
            b.addActionListener(e -> {
                if (b.isSelected() && selected().size() > BookingService.MAX_SEATS) {
                    b.setSelected(false);
                    Ui.info(this, "At most " + BookingService.MAX_SEATS + " seats per booking.");
                }
                updateSummary();
            });
            g.gridx = seat.column();
            g.gridy = seat.row();
            map.add(b, g);
            buttons.add(b);
        }
        // Give empty aisle columns some width.
        ((GridBagLayout) map.getLayout()).columnWidths = new int[]{0, 0, 24, 24, 0, 0, 0};
        updateSummary();
        map.revalidate();
        map.repaint();
    }

    private List<Seat> selected() {
        return buttons.stream().filter(AbstractButton::isSelected).map(b -> b.seat).toList();
    }

    void updateSummary() {
        List<Seat> seats = selected();
        BigDecimal total = seats.stream().map(Seat::fare).reduce(BigDecimal.ZERO, BigDecimal::add);
        summary.setText(seats.isEmpty() ? "No seats selected"
                : "Selected: " + String.join(", ", seats.stream().map(Seat::seatNo).toList())
                + "    Total: " + Ui.money(total));
    }

    private void checkout() {
        List<Seat> seats = selected();
        if (seats.isEmpty()) {
            Ui.info(this, "Select at least one seat.");
            return;
        }
        List<JTextField> names = new ArrayList<>();
        List<JSpinner> ages = new ArrayList<>();
        List<JComboBox<String>> genders = new ArrayList<>();
        JPanel form = new JPanel(new GridLayout(0, 4, 8, 6));
        for (String h : new String[]{"Seat", "Passenger name", "Age", "Gender"}) form.add(new JLabel(h));
        for (Seat seat : seats) {
            JTextField name = new JTextField(14);
            JSpinner age = new JSpinner(new SpinnerNumberModel(30, 1, 120, 1));
            JComboBox<String> gender = new JComboBox<>(new String[]{"Female", "Male", "Other"});
            names.add(name);
            ages.add(age);
            genders.add(gender);
            form.add(new JLabel(seat.seatNo() + " (" + seat.seatClass() + ")"));
            form.add(name);
            form.add(age);
            form.add(gender);
        }
        BigDecimal total = seats.stream().map(Seat::fare).reduce(BigDecimal.ZERO, BigDecimal::add);
        Object[] content = {form, " ", "Amount payable: " + Ui.money(total) + " (simulated payment)"};
        if (JOptionPane.showConfirmDialog(this, content, "Passenger details",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;

        List<Passenger> passengers = new ArrayList<>();
        for (int i = 0; i < seats.size(); i++) {
            passengers.add(new Passenger(seats.get(i).seatNo(), names.get(i).getText(),
                    (Integer) ages.get(i).getValue(), (String) genders.get(i).getSelectedItem()));
        }
        try {
            Booking booking = services.bookings().book(user, trip.id(), passengers);
            Ui.info(this, "Booking confirmed.\nPNR: " + booking.pnr() + "\nSeats: " + booking.seatList()
                    + "\nPaid: " + Ui.money(booking.totalFare()));
            dispose();
        } catch (RuntimeException e) {
            Ui.error(this, e);
            // A validation slip keeps the selection; a lost seat needs a fresh map.
            if (e.getMessage() != null && e.getMessage().contains("just been taken")) loadSeats();
        }
    }
}
