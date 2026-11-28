package com.movie.booking;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@CrossOrigin
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) {
        this.service = service;
    }

    // X-User-Id and X-User-Role are added by the API Gateway
    // after it validates the JWT.

    // ---------------- create booking ----------------
    // Returns a LOCKED booking. Confirm it within 10 minutes.

    @PostMapping("/bookings")
    @ResponseStatus(HttpStatus.CREATED)
    public Booking createBooking(
            @RequestHeader("X-User-Id") Long userId,
            @RequestBody Booking booking) {

        return service.createBooking(
                userId,
                booking.getShowId(),
                booking.getSeatNumber()
        );
    }

    // ---------------- confirm booking ----------------

    @PutMapping("/bookings/{id}/confirm")
    public Booking confirmBooking(
            @PathVariable Long id,
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Role") String role) {

        return service.confirmBooking(
                id,
                userId,
                role
        );
    }

    // ---------------- get booking ----------------

    @GetMapping("/bookings/{id}")
    public Booking getBooking(
            @PathVariable Long id,
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Role") String role) {

        return service.getBooking(
                id,
                userId,
                role
        );
    }

    // ---------------- cancel booking ----------------

    @DeleteMapping("/bookings/{id}")
    public Booking cancelBooking(
            @PathVariable Long id,
            @RequestHeader("X-User-Id") Long userId,
            @RequestHeader("X-User-Role") String role) {

        return service.cancelBooking(
                id,
                userId,
                role
        );
    }

    // ---------------- user bookings ----------------

    @GetMapping("/bookings/user/{userId}")
    public List<Booking> getUserBookings(
            @PathVariable Long userId,
            @RequestHeader("X-User-Id") Long loggedInUserId,
            @RequestHeader("X-User-Role") String role) {

        return service.getUserBookings(
                userId,
                loggedInUserId,
                role
        );
    }
}
