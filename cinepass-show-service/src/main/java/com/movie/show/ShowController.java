package com.movie.show;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@CrossOrigin
public class ShowController {

    @Autowired
    ShowService service;

    // ---------------- shows ----------------

    @GetMapping("/shows")
    public List<Show> getShows(
            @RequestParam(required = false) Long movieId) {

        return service.getShows(movieId);
    }

    @GetMapping("/shows/{id}")
    public Show getShow(
            @PathVariable Long id) {

        return service.getShow(id);
    }

    @PostMapping("/shows")
    public Show addShow(
            @RequestBody Show show) {

        return service.addShow(show);
    }

    @PutMapping("/shows/{id}")
    public Show updateShow(
            @PathVariable Long id,
            @RequestBody Show show) {

        return service.updateShow(id, show);
    }

    // ---------------- seats ----------------

    @GetMapping("/shows/{id}/seats")
    public List<Seat> getSeats(
            @PathVariable Long id) {

        return service.getSeats(id);
    }

    @GetMapping("/shows/{id}/seats/{seatNumber}")
    public Seat getSeat(
            @PathVariable Long id,
            @PathVariable String seatNumber) {

        return service.getSeat(
                id,
                seatNumber
        );
    }

    // ---------------- atomic seat locking ----------------

    @PutMapping("/shows/{id}/seats/{seatNumber}/lock")
    public Seat lockSeat(
            @PathVariable Long id,
            @PathVariable String seatNumber) {

        return service.lockSeat(
                id,
                seatNumber
        );
    }

    // ---------------- atomic seat booking ----------------

    @PutMapping("/shows/{id}/seats/{seatNumber}/book")
    public Seat bookSeat(
            @PathVariable Long id,
            @PathVariable String seatNumber) {

        return service.bookSeat(
                id,
                seatNumber
        );
    }

    // ---------------- release locked seat ----------------

    @PutMapping("/shows/{id}/seats/{seatNumber}/release")
    public Seat releaseSeat(
            @PathVariable Long id,
            @PathVariable String seatNumber) {

        return service.releaseSeat(
                id,
                seatNumber
        );
    }

    // ---------------- internal endpoint ----------------

    @PutMapping("/shows/{id}/seats/{seatNumber}")
    public Seat updateSeatStatus(
            @PathVariable Long id,
            @PathVariable String seatNumber,
            @RequestParam String status) {

        return service.updateSeatStatus(
                id,
                seatNumber,
                status
        );
    }
}