package com.movie.show;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ShowService {

    private static final long SEAT_LOCK_MINUTES = 10;

    @Autowired
    ShowRepository repo;

    @Autowired
    ScreenRepository screenRepo;

    @Autowired
    SeatRepository seatRepo;

    @Autowired
    RestTemplate rest;

    // ---------------- screens ----------------

    public Screen addScreen(Screen screen) {

        if (screen.getScreenName() == null ||
            screen.getScreenName().isBlank() ||
            screen.getCapacity() < 1 ||
            screen.getCapacity() > 260) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "screenName is required and capacity must be between 1 and 260"
            );
        }

        screen.setScreenId(null);

        return screenRepo.save(screen);
    }

    public List<Screen> getScreens() {
        return screenRepo.findAll();
    }

    // ---------------- shows ----------------

    public List<Show> getShows(Long movieId) {

        if (movieId != null) {
            return repo.findByMovieId(movieId);
        }

        return repo.findAll();
    }

    public Show getShow(Long id) {

        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Show not found"
                ));
    }

    // ---------------- add show ----------------

    @Transactional
    public Show addShow(Show show) {

        if (show.getMovieId() == null ||
            show.getScreenId() == null ||
            show.getShowTime() == null) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "movieId, screenId and showTime are required"
            );
        }

        MovieResponse movie;

        try {

            movie = rest.getForObject(
                    "http://movie-service/movies/{id}",
                    MovieResponse.class,
                    show.getMovieId()
            );

            if (movie == null) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Movie not found"
                );
            }

        } catch (HttpClientErrorException.NotFound e) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Movie not found"
            );

        } catch (RestClientException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Movie Service unavailable"
            );
        }

        Screen screen = screenRepo.findById(show.getScreenId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Screen not found"
                ));

        if (movie.getDuration() <= 0) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Movie duration must be greater than 0"
            );
        }

        if (show.getShowTime().isBefore(LocalDateTime.now())) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Show time must be in the future"
            );
        }

        validateShowTime(
                show,
                movie.getDuration()
        );

        show.setShowId(null);
        show.setStatus("ACTIVE");

        Show saved = repo.save(show);

        List<Seat> seats = new ArrayList<>();

        for (int i = 0; i < screen.getCapacity(); i++) {

            Seat seat = new Seat();

            seat.setShowId(saved.getShowId());

            String seatNumber =
                    "" +
                    (char) ('A' + i / 10) +
                    (i % 10 + 1);

            seat.setSeatNumber(seatNumber);
            seat.setStatus("AVAILABLE");
            seat.setLockedUntil(null);

            seats.add(seat);
        }

        seatRepo.saveAll(seats);

        return saved;
    }

    // ---------------- validate show time ----------------

    private void validateShowTime(
            Show newShow,
            int newMovieDuration) {

        LocalDateTime newStart =
                newShow.getShowTime();

        LocalDateTime newEnd =
                newStart.plusMinutes(newMovieDuration);

        List<Show> existingShows =
                repo.findByScreenId(
                        newShow.getScreenId()
                );

        for (Show existingShow : existingShows) {

            if ("CANCELLED".equalsIgnoreCase(
                    existingShow.getStatus())) {

                continue;
            }

            if (existingShow.getShowTime() == null ||
                existingShow.getMovieId() == null) {

                continue;
            }

            MovieResponse existingMovie;

            try {

                existingMovie = rest.getForObject(
                        "http://movie-service/movies/{id}",
                        MovieResponse.class,
                        existingShow.getMovieId()
                );

            } catch (HttpClientErrorException.NotFound e) {

                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Movie information unavailable for existing show"
                );

            } catch (RestClientException e) {

                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Movie Service unavailable"
                );
            }

            if (existingMovie == null ||
                existingMovie.getDuration() <= 0) {

                continue;
            }

            LocalDateTime existingStart =
                    existingShow.getShowTime();

            LocalDateTime existingEnd =
                    existingStart.plusMinutes(
                            existingMovie.getDuration()
                    );

            boolean overlaps =
                    newStart.isBefore(existingEnd) &&
                    newEnd.isAfter(existingStart);

            if (overlaps) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Show overlaps with an existing show on this screen"
                );
            }
        }
    }

    // ---------------- update show ----------------

    public Show updateShow(
            Long id,
            Show newShow) {

        Show show = getShow(id);

        if (newShow.getShowTime() != null) {

            show.setShowTime(
                    newShow.getShowTime()
            );
        }

        if (newShow.getPrice() > 0) {

            show.setPrice(
                    newShow.getPrice()
            );
        }

        if (newShow.getStatus() != null) {

            if (!newShow.getStatus().equals("ACTIVE") &&
                !newShow.getStatus().equals("CANCELLED")) {

                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "status must be ACTIVE or CANCELLED"
                );
            }

            show.setStatus(
                    newShow.getStatus()
            );
        }

        return repo.save(show);
    }

    // ---------------- seat map ----------------

    public List<Seat> getSeats(Long showId) {

        getShow(showId);

        return seatRepo.findByShowIdOrderBySeatIdAsc(showId);
    }

    public Seat getSeat(
            Long showId,
            String seatNumber) {

        Seat seat =
                seatRepo.findByShowIdAndSeatNumber(
                        showId,
                        seatNumber
                );

        if (seat == null) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Seat not found"
            );
        }

        return seat;
    }

    // ---------------- atomic seat locking ----------------

    @Transactional
    public Seat lockSeat(
            Long showId,
            String seatNumber) {

        getShow(showId);

        LocalDateTime now =
                LocalDateTime.now();

        LocalDateTime lockedUntil =
                now.plusMinutes(SEAT_LOCK_MINUTES);

        int updatedRows =
                seatRepo.lockSeat(
                        showId,
                        seatNumber,
                        now,
                        lockedUntil
                );

        if (updatedRows == 0) {

            Seat seat =
                    getSeat(showId, seatNumber);

            if ("BOOKED".equals(seat.getStatus())) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Seat is already booked"
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seat is already locked"
            );
        }

        return getSeat(
                showId,
                seatNumber
        );
    }

    // ---------------- atomic seat booking ----------------

    @Transactional
    public Seat bookSeat(
            Long showId,
            String seatNumber) {

        getShow(showId);

        LocalDateTime now =
                LocalDateTime.now();

        int updatedRows =
                seatRepo.bookSeat(
                        showId,
                        seatNumber,
                        now
                );

        if (updatedRows == 0) {

            Seat seat =
                    getSeat(showId, seatNumber);

            if ("BOOKED".equals(seat.getStatus())) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Seat is already booked"
                );
            }

            if ("LOCKED".equals(seat.getStatus()) &&
                seat.getLockedUntil() != null &&
                !seat.getLockedUntil().isAfter(now)) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Seat lock has expired"
                );
            }

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seat must be locked before booking"
            );
        }

        return getSeat(
                showId,
                seatNumber
        );
    }

    // ---------------- release seat ----------------

    @Transactional
    public Seat releaseSeat(
            Long showId,
            String seatNumber) {

        getShow(showId);

        int updatedRows =
                seatRepo.releaseSeat(
                        showId,
                        seatNumber
                );

        if (updatedRows == 0) {

            Seat seat =
                    getSeat(showId, seatNumber);

            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Seat cannot be released in its current state: "
                            + seat.getStatus()
            );
        }

        return getSeat(
                showId,
                seatNumber
        );
    }

    // ---------------- release expired locks ----------------

    @Transactional
    public int releaseExpiredLocks() {

        return seatRepo.releaseExpiredLocks(
                LocalDateTime.now()
        );
    }

    // ---------------- legacy status update ----------------

    @Transactional
    public Seat updateSeatStatus(
            Long showId,
            String seatNumber,
            String status) {

        if (!status.equals("AVAILABLE") &&
            !status.equals("LOCKED") &&
            !status.equals("BOOKED")) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "status must be AVAILABLE, LOCKED or BOOKED"
            );
        }

        if ("LOCKED".equals(status)) {

            return lockSeat(
                    showId,
                    seatNumber
            );
        }

        if ("BOOKED".equals(status)) {

            return bookSeat(
                    showId,
                    seatNumber
            );
        }

        return releaseSeat(
                showId,
                seatNumber
        );
    }
}