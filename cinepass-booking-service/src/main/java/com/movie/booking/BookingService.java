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

    @Autowired
    private BookingRepository repo;

    @Autowired
    private RestTemplate rest;

    // ---------------------------------------------------------
    // CREATE BOOKING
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

        // -----------------------------------------------------
        // 1. Verify show and seat
        // -----------------------------------------------------

        checkShowAndSeat(
                showId,
                seatNumber
        );

        // -----------------------------------------------------
        // 2. Atomically lock seat in Show Service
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
        // 3. Create local booking
        // -----------------------------------------------------

        Booking booking;

        try {

            booking = createLocalBooking(
                    userId,
                    showId,
                    seatNumber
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

        // -----------------------------------------------------
        // 4. Process payment
        // -----------------------------------------------------

        if (!processPayment(booking)) {

            releaseBooking(booking);

            throw new ResponseStatusException(
                    HttpStatus.PAYMENT_REQUIRED,
                    "Payment failed"
            );
        }

        // -----------------------------------------------------
        // 5. Confirm local booking
        // -----------------------------------------------------

        booking.setStatus("CONFIRMED");

        repo.save(booking);

        // -----------------------------------------------------
        // 6. Convert Show Service LOCKED -> BOOKED
        // -----------------------------------------------------

        if (!bookShowSeat(
                showId,
                seatNumber)) {

            booking.setStatus("CANCELLED");
            booking.setSeatKey(null);

            repo.save(booking);

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Unable to confirm seat with Show Service"
            );
        }

        return booking;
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
    // CREATE LOCAL BOOKING
    // ---------------------------------------------------------

    private Booking createLocalBooking(
            Long userId,
            Long showId,
            String seatNumber) {

        Booking booking = new Booking();

        booking.setUserId(userId);
        booking.setShowId(showId);
        booking.setSeatNumber(seatNumber);
        booking.setStatus("LOCKED");
        booking.setBookedAt(
                LocalDateTime.now()
        );

        booking.setSeatKey(
                showId + "-" + seatNumber
        );

        return repo.saveAndFlush(booking);
    }

    // ---------------------------------------------------------
    // SHOW SERVICE - CHECK SHOW AND SEAT
    // ---------------------------------------------------------

    private void checkShowAndSeat(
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

        } catch (RestClientException e) {

            return false;
        }
    }

    // ---------------------------------------------------------
    // RELEASE LOCAL BOOKING
    // ---------------------------------------------------------

    private void releaseBooking(
            Booking booking) {

        booking.setStatus("CANCELLED");
        booking.setSeatKey(null);

        repo.save(booking);

        releaseShowSeat(
                booking.getShowId(),
                booking.getSeatNumber()
        );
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