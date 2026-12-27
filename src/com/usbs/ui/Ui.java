package com.usbs.ui;

import com.usbs.service.BookingException;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;

/** Small shared helpers so every screen looks and behaves the same. */
public final class Ui {

    static final DateTimeFormatter WHEN = DateTimeFormatter.ofPattern("dd MMM yyyy, HH:mm", Locale.ENGLISH);
    static final Color HEADER = new Color(0x1F3A5F);

    private Ui() { }

    public static void installTheme() {
        for (var look : UIManager.getInstalledLookAndFeels()) {
            if (look.getName().equals("Nimbus")) {
                try { UIManager.setLookAndFeel(look.getClassName()); }
                catch (Exception ignored) { /* the default look is fine */ }
            }
        }
    }

    static String money(BigDecimal amount) {
        NumberFormat f = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return "Rs. " + f.format(amount);
    }

    static JPanel header(String title, Component right) {
        JPanel bar = new JPanel(new BorderLayout()) {
            @Override protected void paintComponent(Graphics g) {
                g.setColor(HEADER);
                g.fillRect(0, 0, getWidth(), getHeight());
            }
        };
        bar.setBorder(new EmptyBorder(12, 16, 12, 16));
        JLabel label = new JLabel(title);
        label.setForeground(Color.WHITE);
        label.setFont(label.getFont().deriveFont(Font.BOLD, 18f));
        bar.add(label, BorderLayout.WEST);
        if (right != null) bar.add(right, BorderLayout.EAST);
        return bar;
    }

    static JPanel row(Component... items) {
        JPanel p = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        for (Component c : items) p.add(c);
        return p;
    }

    static JButton button(String text, Runnable action) {
        JButton b = new JButton(text);
        b.addActionListener(e -> action.run());
        return b;
    }

    static DefaultTableModel model(String... columns) {
        return new DefaultTableModel(columns, 0) {
            @Override public boolean isCellEditable(int r, int c) { return false; }
        };
    }

    static JTable table(DefaultTableModel model) {
        JTable t = new JTable(model);
        t.setRowHeight(26);
        t.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        t.getTableHeader().setReorderingAllowed(false);
        t.setFillsViewportHeight(true);
        return t;
    }

    static void info(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Seat Booking", JOptionPane.INFORMATION_MESSAGE);
    }

    static void error(Component parent, Throwable t) {
        String message = t instanceof BookingException || t instanceof IllegalArgumentException
                ? t.getMessage() : "Something went wrong: " + t.getMessage();
        JOptionPane.showMessageDialog(parent, message, "Seat Booking", JOptionPane.WARNING_MESSAGE);
    }

    static boolean confirm(Component parent, String question) {
        return JOptionPane.showConfirmDialog(parent, question, "Please confirm",
                JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION;
    }

    /** Runs database work off the event thread, then hands the result back to it. */
    static <T> void run(Component parent, Callable<T> work, Consumer<T> onDone) {
        parent.setCursor(Cursor.getPredefinedCursor(Cursor.WAIT_CURSOR));
        new SwingWorker<T, Void>() {
            @Override protected T doInBackground() throws Exception { return work.call(); }

            @Override protected void done() {
                parent.setCursor(Cursor.getDefaultCursor());
                try {
                    onDone.accept(get());
                } catch (ExecutionException e) {
                    error(parent, e.getCause());
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }.execute();
    }
}
