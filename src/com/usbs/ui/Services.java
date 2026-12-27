package com.usbs.ui;

import com.usbs.service.AuthService;
import com.usbs.service.BookingService;
import com.usbs.service.TripService;

public record Services(AuthService auth, TripService trips, BookingService bookings) { }
