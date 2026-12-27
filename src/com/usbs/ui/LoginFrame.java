package com.usbs.ui;

import com.usbs.model.User;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.Arrays;

public class LoginFrame extends JFrame {

    private final Services services;
    private final JTextField username = new JTextField(18);
    private final JPasswordField password = new JPasswordField(18);

    public LoginFrame(Services services) {
        super("Unified Seat Booking System - Sign in");
        this.services = services;
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        JPanel form = new JPanel(new GridBagLayout());
        form.setBorder(new EmptyBorder(20, 32, 12, 32));
        GridBagConstraints g = new GridBagConstraints();
        g.insets = new Insets(5, 5, 5, 5);
        g.anchor = GridBagConstraints.WEST;
        g.fill = GridBagConstraints.HORIZONTAL;
        g.gridy = 0; form.add(new JLabel("Username"), g); form.add(username, g);
        g.gridy = 1; form.add(new JLabel("Password"), g); form.add(password, g);

        JButton signIn = Ui.button("Sign in", this::signIn);
        JPanel buttons = Ui.row(signIn, Ui.button("Create account", this::register));
        g.gridy = 2; g.gridx = 1; form.add(buttons, g);
        JLabel hint = new JLabel("Demo: demo / demo1234     Admin: admin / admin123");
        hint.setForeground(Color.GRAY);
        g.gridy = 3; g.gridx = 0; g.gridwidth = 2; form.add(hint, g);

        add(Ui.header("Unified Seat Booking: Bus, Train, Flight", null), BorderLayout.NORTH);
        add(form, BorderLayout.CENTER);
        getRootPane().setDefaultButton(signIn);
        pack();
        setLocationRelativeTo(null);
    }

    private void signIn() {
        char[] secret = password.getPassword();
        String text = new String(secret);
        Arrays.fill(secret, '\0');
        Ui.run(this, () -> services.auth().login(username.getText(), text), this::open);
    }

    private void register() {
        JTextField name = new JTextField(18);
        JTextField user = new JTextField(18);
        JPasswordField pass = new JPasswordField(18);
        Object[] fields = {"Full name", name, "Username", user, "Password (8+ characters)", pass};
        if (JOptionPane.showConfirmDialog(this, fields, "Create account",
                JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        // Self-registration always creates a customer, never an administrator.
        Ui.run(this, () -> services.auth().register(user.getText(), new String(pass.getPassword()),
                name.getText(), User.Role.CUSTOMER), this::open);
    }

    private void open(User user) {
        new MainFrame(services, user).setVisible(true);
        dispose();
    }
}
