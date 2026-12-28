package com.movie.booking;

import java.time.LocalDateTime;

public record BookingTicket(
        String ticketReference,
        Long bookingId,
        Long showId,
        String seatNumber,
        LocalDateTime bookedAt) {
}
