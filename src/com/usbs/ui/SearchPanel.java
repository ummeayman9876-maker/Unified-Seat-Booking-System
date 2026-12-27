package com.usbs.ui;

import com.usbs.model.TransportMode;
import com.usbs.model.Trip;
import com.usbs.model.User;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

/** Search across all three transport modes from one form. */
class SearchPanel extends JPanel {

    private final Services services;
    private final User user;
    private final Runnable onBooked;
    private final JComboBox<Object> mode = new JComboBox<>(
            new Object[]{"All", TransportMode.BUS, TransportMode.TRAIN, TransportMode.FLIGHT});
    private final JComboBox<String> from = new JComboBox<>();
    private final JComboBox<String> to = new JComboBox<>();
    private final JTextField date = new JTextField(9);
    private final DefaultTableModel model = Ui.model("Type", "Code", "Operator", "From", "To",
            "Departure", "Arrival", "Fare from", "Seats left");
    final JTable table = Ui.table(model);
    List<Trip> trips = List.of();

    SearchPanel(Services services, User user, Runnable onBooked) {
        super(new BorderLayout());
        this.services = services;
        this.user = user;
        this.onBooked = onBooked;
        date.setToolTipText("yyyy-mm-dd, or leave blank for all dates");
        fillCities();

        add(Ui.row(new JLabel("Type"), mode, new JLabel("From"), from, new JLabel("To"), to,
                new JLabel("Date (yyyy-mm-dd)"), date, Ui.button("Search", this::search)), BorderLayout.NORTH);
        add(new JScrollPane(table), BorderLayout.CENTER);
        add(Ui.row(Ui.button("Choose seats", this::chooseSeats),
                new JLabel("Select a trip, or double-click it.")), BorderLayout.SOUTH);
        table.addMouseListener(new java.awt.event.MouseAdapter() {
            @Override public void mouseClicked(java.awt.event.MouseEvent e) {
                if (e.getClickCount() == 2) chooseSeats();
            }
        });
        int[] widths = {55, 70, 140, 85, 75, 140, 140, 90, 70};
        for (int i = 0; i < widths.length; i++) table.getColumnModel().getColumn(i).setPreferredWidth(widths[i]);
        search();
    }

    /** Refreshes city lists (new trips may add cities) and results. */
    void reload() {
        fillCities();
        search();
    }

    private void fillCities() {
        List<String> cities = services.trips().cities();
        for (JComboBox<String> box : List.of(from, to)) {
            Object selected = box.getSelectedItem();
            box.removeAllItems();
            box.addItem("Any");
            cities.forEach(box::addItem);
            if (selected != null) box.setSelectedItem(selected);
        }
    }

    private void search() {
        LocalDate day = null;
        if (!date.getText().isBlank()) {
            try {
                day = LocalDate.parse(date.getText().trim());
            } catch (DateTimeParseException e) {
                Ui.info(this, "Enter the date as yyyy-mm-dd.");
                return;
            }
        }
        TransportMode m = mode.getSelectedItem() instanceof TransportMode t ? t : null;
        String source = from.getSelectedIndex() > 0 ? (String) from.getSelectedItem() : null;
        String destination = to.getSelectedIndex() > 0 ? (String) to.getSelectedItem() : null;
        LocalDate chosen = day;
        Ui.run(this, () -> services.trips().search(m, source, destination, chosen), this::show);
    }

    private void show(List<Trip> found) {
        trips = found;
        model.setRowCount(0);
        for (Trip t : found) {
            model.addRow(new Object[]{t.mode(), t.code(), t.operator(), t.source(), t.destination(),
                    t.departure().format(Ui.WHEN), t.arrival().format(Ui.WHEN),
                    Ui.money(t.baseFare()), t.availableSeats()});
        }
    }

    private void chooseSeats() {
        int row = table.getSelectedRow();
        if (row < 0) {
            Ui.info(this, "Select a trip first.");
            return;
        }
        new SeatDialog(SwingUtilities.getWindowAncestor(this), services, user, trips.get(row)).setVisible(true);
        search();
        onBooked.run();
    }
}
