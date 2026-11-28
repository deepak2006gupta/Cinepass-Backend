package com.movie.booking;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class BookingService {

    // Must be the same as SEAT_LOCK_MINUTES in Show Service.
    private static final long LOCK_MINUTES = 10;

    @Autowired
    private BookingRepository repo;

    @Autowired
    private RestTemplate rest;

    // ---------------------------------------------------------
    // CREATE BOOKING
    //
    // Locks the seat and creates a LOCKED booking.
    // The user must call PUT /bookings/{id}/confirm within
    // 10 minutes, otherwise the booking EXPIRES and the seat
    // is released.
    // ---------------------------------------------------------

    public Booking createBooking(
            Long userId,
            Long showId,
            String seatNumber) {

        if (userId == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "User ID is required"
            );
        }

        if (showId == null ||
            seatNumber == null ||
            seatNumber.isBlank()) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "showId and seatNumber are required"
            );
        }

        seatNumber = seatNumber.trim().toUpperCase();

        // Taken before the seat is locked, so the booking always
        // expires slightly BEFORE the seat lock in Show Service.
        LocalDateTime expiresAt =
                LocalDateTime.now().plusMinutes(LOCK_MINUTES);

        // -----------------------------------------------------
        // 1. Verify show and seat (also returns the show price)
        // -----------------------------------------------------

        double price = checkShowAndSeat(
                showId,
                seatNumber
        );

        // -----------------------------------------------------
        // 2. If an old booking for this seat is already past its
        //    expiry time, expire it now instead of waiting for
        //    the scheduler.
        // -----------------------------------------------------

        expireStaleBookingForSeat(
                showId,
                seatNumber
        );

        // -----------------------------------------------------
        // 3. Atomically lock seat in Show Service
        // -----------------------------------------------------

        boolean locked =
                lockShowSeat(
                        showId,
                        seatNumber
                );

        if (!locked) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seat is already booked or locked"
            );
        }

        // -----------------------------------------------------
        // 4. Create local booking with status LOCKED
        // -----------------------------------------------------

        try {

            return createLocalBooking(
                    userId,
                    showId,
                    seatNumber,
                    price,
                    expiresAt
            );

        } catch (DataIntegrityViolationException
                | CannotAcquireLockException e) {

            releaseShowSeat(
                    showId,
                    seatNumber
            );

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seat could not be reserved"
            );

        } catch (RuntimeException e) {

            releaseShowSeat(
                    showId,
                    seatNumber
            );

            throw e;
        }
    }

    // ---------------------------------------------------------
    // CONFIRM BOOKING
    // ---------------------------------------------------------

    public Booking confirmBooking(
            Long id,
            Long userId,
            String role) {

        Booking booking =
                getBooking(
                        id,
                        userId,
                        role
                );

        if ("CONFIRMED".equals(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booking is already confirmed"
            );
        }

        if ("CANCELLED".equals(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booking is cancelled"
            );
        }

        if ("EXPIRED".equals(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booking has expired"
            );
        }

        // status is LOCKED from here on

        LocalDateTime now =
                LocalDateTime.now();

        if (booking.getExpiresAt() == null ||
            !booking.getExpiresAt().isAfter(now)) {

            expireBooking(booking);

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booking has expired"
            );
        }

        // -----------------------------------------------------
        // Payment (mocked)
        // -----------------------------------------------------

        if (!processPayment(booking)) {

            repo.closeIfLocked(
                    booking.getBookingId(),
                    "CANCELLED",
                    LocalDateTime.now()
            );

            releaseShowSeat(
                    booking.getShowId(),
                    booking.getSeatNumber()
            );

            throw new ResponseStatusException(
                    HttpStatus.PAYMENT_REQUIRED,
                    "Payment failed"
            );
        }

        // -----------------------------------------------------
        // Show Service: LOCKED -> BOOKED
        // -----------------------------------------------------

        if (!bookShowSeat(
                booking.getShowId(),
                booking.getSeatNumber())) {

            repo.closeIfLocked(
                    booking.getBookingId(),
                    "CANCELLED",
                    LocalDateTime.now()
            );

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to confirm seat with Show Service"
            );
        }

        // -----------------------------------------------------
        // Local booking: LOCKED -> CONFIRMED
        // -----------------------------------------------------

        int updated =
                repo.confirmIfLocked(
                        booking.getBookingId(),
                        LocalDateTime.now()
                );

        if (updated == 0) {

            // The scheduler expired the booking at the very same
            // moment. Undo the seat so nothing stays BOOKED.

            releaseShowSeat(
                    booking.getShowId(),
                    booking.getSeatNumber()
            );

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Booking has expired"
            );
        }

        return repo.findById(booking.getBookingId())
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "Booking not found"
                        )
                );
    }

    // ---------------------------------------------------------
    // GET BOOKING
    // ---------------------------------------------------------

    public Booking getBooking(
            Long id,
            Long userId,
            String role) {

        Booking booking =
                repo.findById(id)
                        .orElseThrow(() ->
                                new ResponseStatusException(
                                        HttpStatus.NOT_FOUND,
                                        "Booking not found"
                                )
                        );

        if (!"ADMIN".equalsIgnoreCase(role)
                && !booking.getUserId().equals(userId)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "This is not your booking"
            );
        }

        return booking;
    }

    // ---------------------------------------------------------
    // CANCEL BOOKING
    // ---------------------------------------------------------

    public Booking cancelBooking(
            Long id,
            Long userId,
            String role) {

        Booking booking =
                getBooking(
                        id,
                        userId,
                        role
                );

        if ("CANCELLED".equals(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Booking is already cancelled"
            );
        }

        if ("EXPIRED".equals(booking.getStatus())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Booking has already expired"
            );
        }

        // -----------------------------------------------------
        // Release the physical seat in Show Service.
        //
        // This must happen for both:
        //
        // LOCKED    -> AVAILABLE
        // CONFIRMED -> BOOKED -> AVAILABLE
        // -----------------------------------------------------

        boolean released =
                releaseShowSeat(
                        booking.getShowId(),
                        booking.getSeatNumber()
                );

        if (!released) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to release seat with Show Service"
            );
        }

        // -----------------------------------------------------
        // Mark local booking as cancelled
        // -----------------------------------------------------

        booking.setStatus("CANCELLED");

        // Clear unique seat key so the seat can be booked again.
        booking.setSeatKey(null);

        booking.setUpdatedAt(
                LocalDateTime.now()
        );

        repo.save(booking);

        return booking;
    }

    // ---------------------------------------------------------
    // USER BOOKINGS
    // ---------------------------------------------------------

    public List<Booking> getUserBookings(
            Long pathUserId,
            Long userId,
            String role) {

        if (!"ADMIN".equalsIgnoreCase(role)
                && !pathUserId.equals(userId)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "You can only see your own bookings"
            );
        }

        return repo.findByUserId(pathUserId);
    }

    // ---------------------------------------------------------
    // EXPIRE BOOKINGS (called by BookingExpirationScheduler)
    // ---------------------------------------------------------

    public int expireDueBookings() {

        List<Booking> due =
                repo.findByStatusAndExpiresAtLessThanEqual(
                        "LOCKED",
                        LocalDateTime.now()
                );

        int expired = 0;

        for (Booking booking : due) {

            try {

                if (expireBooking(booking)) {
                    expired++;
                }

            } catch (RuntimeException e) {

                // one bad booking must not stop the others
                System.out.println(
                        "Could not expire booking " +
                        booking.getBookingId() +
                        ": " + e.getMessage()
                );
            }
        }

        return expired;
    }

    // ---------------------------------------------------------
    // EXPIRE ONE BOOKING
    //
    // The atomic update only succeeds if the booking is still
    // LOCKED and its time is really over. Then the seat is
    // released in Show Service.
    // ---------------------------------------------------------

    private boolean expireBooking(
            Booking booking) {

        int updated =
                repo.expireIfDue(
                        booking.getBookingId(),
                        LocalDateTime.now()
                );

        if (updated == 0) {
            return false;
        }

        try {

            releaseShowSeat(
                    booking.getShowId(),
                    booking.getSeatNumber()
            );

        } catch (RuntimeException e) {

            // Not serious: the seat lock in Show Service
            // also expires by itself.
        }

        return true;
    }

    private void expireStaleBookingForSeat(
            Long showId,
            String seatNumber) {

        Booking existing =
                repo.findBySeatKey(
                        showId + "-" + seatNumber
                );

        if (existing != null &&
            "LOCKED".equals(existing.getStatus())) {

            expireBooking(existing);
        }
    }

    // ---------------------------------------------------------
    // CREATE LOCAL BOOKING
    // ---------------------------------------------------------

    private Booking createLocalBooking(
            Long userId,
            Long showId,
            String seatNumber,
            double price,
            LocalDateTime expiresAt) {

        LocalDateTime now =
                LocalDateTime.now();

        Booking booking = new Booking();

        booking.setUserId(userId);
        booking.setShowId(showId);
        booking.setSeatNumber(seatNumber);
        booking.setStatus("LOCKED");
        booking.setBookedAt(now);
        booking.setUpdatedAt(now);
        booking.setExpiresAt(expiresAt);
        booking.setTotalAmount(price);

        booking.setSeatKey(
                showId + "-" + seatNumber
        );

        return repo.saveAndFlush(booking);
    }

    // ---------------------------------------------------------
    // SHOW SERVICE - CHECK SHOW AND SEAT
    // Returns the show price.
    // ---------------------------------------------------------

    private double checkShowAndSeat(
            Long showId,
            String seatNumber) {

        try {

            Map<?, ?> show =
                    rest.getForObject(
                            "http://show-service/shows/{id}",
                            Map.class,
                            showId
                    );

            if (show == null) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Show not found"
                );
            }

            Object status =
                    show.get("status");

            if (!"ACTIVE".equals(status)) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Show is not active"
                );
            }

            rest.getForObject(
                    "http://show-service/shows/{id}/seats/{seat}",
                    Map.class,
                    showId,
                    seatNumber
            );

            Object price =
                    show.get("price");

            if (price instanceof Number) {
                return ((Number) price).doubleValue();
            }

            return 0.0;

        } catch (HttpClientErrorException.NotFound e) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Show or seat not found"
            );

        } catch (ResponseStatusException e) {

            throw e;

        } catch (RestClientException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Show Service unavailable"
            );
        }
    }

    // ---------------------------------------------------------
    // SHOW SERVICE - LOCK SEAT
    // ---------------------------------------------------------

    private boolean lockShowSeat(
            Long showId,
            String seatNumber) {

        try {

            rest.put(
                    "http://show-service/shows/{showId}/seats/{seatNumber}/lock",
                    null,
                    showId,
                    seatNumber
            );

            return true;

        } catch (HttpClientErrorException.Conflict e) {

            return false;

        } catch (RestClientException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Show Service unavailable"
            );
        }
    }

    // ---------------------------------------------------------
    // SHOW SERVICE - BOOK SEAT
    // ---------------------------------------------------------

    private boolean bookShowSeat(
            Long showId,
            String seatNumber) {

        try {

            rest.put(
                    "http://show-service/shows/{showId}/seats/{seatNumber}/book",
                    null,
                    showId,
                    seatNumber
            );

            return true;

        } catch (RestClientException e) {

            return false;
        }
    }

    // ---------------------------------------------------------
    // SHOW SERVICE - RELEASE SEAT
    // ---------------------------------------------------------

    private boolean releaseShowSeat(
            Long showId,
            String seatNumber) {

        try {

            rest.put(
                    "http://show-service/shows/{showId}/seats/{seatNumber}/release",
                    null,
                    showId,
                    seatNumber
            );

            return true;

        } catch (HttpClientErrorException.Conflict e) {

            // Show Service answers 409 when the seat is already
            // AVAILABLE (for example its lock already expired).
            // The seat is free, so this is a success for us.
            return true;

        } catch (RestClientException e) {

            return false;
        }
    }

    // ---------------------------------------------------------
    // PAYMENT
    // ---------------------------------------------------------

    /**
     * Payment is currently mocked.
     * Replace this with a Payment Service later.
     */
    private boolean processPayment(
            Booking booking) {

        return true;
    }
}
