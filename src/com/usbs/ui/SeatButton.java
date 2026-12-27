package com.usbs.ui;

import com.usbs.model.Seat;
import com.usbs.model.SeatClass;

import javax.swing.*;
import java.awt.*;

/** Custom-painted seat, so its colour does not depend on the look and feel. */
class SeatButton extends JToggleButton {

    static final Color FREE = new Color(0xE3F2E6);
    static final Color PREMIUM = new Color(0xFFF0C2);
    static final Color CHOSEN = new Color(0x2E7D32);
    static final Color TAKEN = new Color(0xB0B0B0);

    final Seat seat;

    SeatButton(Seat seat) {
        this.seat = seat;
        setEnabled(!seat.booked());
        setPreferredSize(new Dimension(56, 34));
        setContentAreaFilled(false);
        setBorderPainted(false);
        setFocusPainted(false);
        setToolTipText(seat.seatNo() + ": " + seat.seatClass() + ", " + Ui.money(seat.fare())
                + (seat.booked() ? " (booked)" : ""));
    }

    static Color colourFor(SeatClass c) {
        return c == SeatClass.PREMIUM || c == SeatClass.BUSINESS || c == SeatClass.AC ? PREMIUM : FREE;
    }

    @Override protected void paintComponent(Graphics g) {
        Graphics2D g2 = (Graphics2D) g.create();
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g2.setColor(seat.booked() ? TAKEN : isSelected() ? CHOSEN : colourFor(seat.seatClass()));
        g2.fillRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
        g2.setColor(Color.DARK_GRAY);
        g2.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 10, 10);
        g2.setColor(isSelected() ? Color.WHITE : Color.BLACK);
        g2.setFont(getFont().deriveFont(11f));
        FontMetrics fm = g2.getFontMetrics();
        g2.drawString(seat.seatNo(), (getWidth() - fm.stringWidth(seat.seatNo())) / 2,
                (getHeight() + fm.getAscent()) / 2 - 2);
        g2.dispose();
    }
}
