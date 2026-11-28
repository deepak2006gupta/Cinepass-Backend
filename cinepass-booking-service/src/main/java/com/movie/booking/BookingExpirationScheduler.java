package com.movie.booking;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class BookingExpirationScheduler {

    @Autowired
    BookingService service;

    // Every 30 seconds: LOCKED bookings that were not confirmed
    // in time become EXPIRED and their seats are released.
    @Scheduled(fixedRate = 30000)
    public void expireBookings() {

        int expired = service.expireDueBookings();

        if (expired > 0) {
            System.out.println(
                    "Expired " + expired +
                    " unconfirmed booking(s)."
            );
        }
    }
}
