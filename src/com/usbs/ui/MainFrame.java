package com.usbs.ui;

import com.usbs.model.User;

import javax.swing.*;
import java.awt.*;

public class MainFrame extends JFrame {

    final JTabbedPane tabs = new JTabbedPane();

    public MainFrame(Services services, User user) {
        super("Unified Seat Booking System");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JButton logout = Ui.button("Sign out", () -> {
            new LoginFrame(services).setVisible(true);
            dispose();
        });
        JLabel who = new JLabel(user.fullName() + (user.isAdmin() ? " (Admin)" : ""));
        who.setForeground(Color.WHITE);
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        right.add(who);
        right.add(logout);

        BookingsPanel myBookings = new BookingsPanel(services, user);
        SearchPanel search = new SearchPanel(services, user, myBookings::refresh);
        tabs.addTab("Search and book", search);
        tabs.addTab("My bookings", myBookings);
        if (user.isAdmin()) tabs.addTab("Administration", new AdminPanel(services, user, search::reload));
        tabs.addChangeListener(e -> {
            Component selected = tabs.getSelectedComponent();
            if (selected == search) search.reload();
            if (selected == myBookings) myBookings.refresh();
            if (selected instanceof AdminPanel admin) admin.refresh();
        });

        add(Ui.header("Unified Seat Booking", right), BorderLayout.NORTH);
        add(tabs, BorderLayout.CENTER);
        setSize(1000, 620);
        setLocationRelativeTo(null);
    }
}
