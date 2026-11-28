package com.movie.show;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ShowServiceTest {

    @Mock
    ShowRepository repo;

    @Mock
    ScreenRepository screenRepo;

    @Mock
    SeatRepository seatRepo;

    @Mock
    org.springframework.web.client.RestTemplate rest;

    @InjectMocks
    ShowService service;

    private Screen screen(Long id, int capacity) {
        Screen s = new Screen();
        s.setScreenId(id);
        s.setScreenName("Screen 1");
        s.setCapacity(capacity);
        return s;
    }

    private Show show(Long id, Long movieId, Long screenId,
                      LocalDateTime time, String status) {
        Show s = new Show();
        s.setShowId(id);
        s.setMovieId(movieId);
        s.setScreenId(screenId);
        s.setShowTime(time);
        s.setPrice(250);
        s.setStatus(status);
        return s;
    }

    private MovieResponse movie(int duration) {
        MovieResponse m = new MovieResponse();
        m.setMovieId(1L);
        m.setTitle("Test Movie");
        m.setDuration(duration);
        return m;
    }

    private Seat seat(String number, String status) {
        Seat s = new Seat();
        s.setSeatId(1L);
        s.setShowId(1L);
        s.setSeatNumber(number);
        s.setStatus(status);
        return s;
    }

    private void assertStatus(ResponseStatusException ex,
                              HttpStatus expected) {
        assertEquals(expected, ex.getStatusCode());
    }

    // SCREEN TESTS

    @Test
    void addScreen_success() {
        Screen input = screen(null, 100);

        when(screenRepo.save(any(Screen.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        Screen result = service.addScreen(input);

        assertEquals("Screen 1", result.getScreenName());
        assertEquals(100, result.getCapacity());
        verify(screenRepo).save(input);
    }

    @Test
    void addScreen_invalidName() {
        Screen input = screen(null, 100);
        input.setScreenName(" ");

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addScreen(input));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
        verify(screenRepo, never()).save(any());
    }

    @Test
    void addScreen_invalidCapacity() {
        Screen input = screen(null, 261);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addScreen(input));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
    }

    @Test
    void getScreens_returnsAll() {
        when(screenRepo.findAll()).thenReturn(List.of(
                screen(1L, 50), screen(2L, 100)));

        assertEquals(2, service.getScreens().size());
    }

    // SHOW RETRIEVAL TESTS

    @Test
    void getShows_all() {
        when(repo.findAll()).thenReturn(List.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        assertEquals(1, service.getShows(null).size());
        verify(repo).findAll();
    }

    @Test
    void getShows_byMovieId() {
        when(repo.findByMovieId(5L)).thenReturn(List.of(
                show(1L, 5L, 1L, LocalDateTime.now(), "ACTIVE")));

        assertEquals(1, service.getShows(5L).size());
        verify(repo).findByMovieId(5L);
    }

    @Test
    void getShow_notFound() {
        when(repo.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getShow(99L));

        assertStatus(ex, HttpStatus.NOT_FOUND);
    }

    // SHOW CREATION TESTS

    @Test
    void addShow_missingRequiredFields() {
        Show input = new Show();

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
        verifyNoInteractions(rest);
    }

    @Test
    void addShow_movieNotFound() {
        Show input = show(null, 1L, 1L,
                LocalDateTime.now().plusDays(1), null);

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenThrow(HttpClientErrorException.NotFound.class);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.NOT_FOUND);
    }

    @Test
    void addShow_movieServiceUnavailable() {
        Show input = show(null, 1L, 1L,
                LocalDateTime.now().plusDays(1), null);

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenThrow(new RestClientException("Unavailable"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void addShow_screenNotFound() {
        Show input = show(null, 1L, 5L,
                LocalDateTime.now().plusDays(1), null);

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenReturn(movie(120));

        when(screenRepo.findById(5L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.NOT_FOUND);
    }

    @Test
    void addShow_pastTime() {
        Show input = show(null, 1L, 1L,
                LocalDateTime.now().minusDays(1), null);

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenReturn(movie(120));

        when(screenRepo.findById(1L))
                .thenReturn(Optional.of(screen(1L, 50)));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
    }

    @Test
    void addShow_success_generatesSeats() {
        LocalDateTime future = LocalDateTime.now().plusDays(1);

        Show input = show(null, 1L, 1L, future, null);

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenReturn(movie(120));

        when(screenRepo.findById(1L))
                .thenReturn(Optional.of(screen(1L, 12)));

        when(repo.findByScreenId(1L)).thenReturn(List.of());

        when(repo.save(any(Show.class))).thenAnswer(inv -> {
            Show saved = inv.getArgument(0);
            saved.setShowId(10L);
            return saved;
        });

        when(seatRepo.saveAll(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));

        Show result = service.addShow(input);

        assertEquals(10L, result.getShowId());
        assertEquals("ACTIVE", result.getStatus());

        org.mockito.ArgumentCaptor<List<Seat>> captor =
                org.mockito.ArgumentCaptor.forClass(List.class);

        verify(seatRepo).saveAll(captor.capture());

        List<Seat> seats = captor.getValue();

        assertEquals(12, seats.size());
        assertEquals("A1", seats.get(0).getSeatNumber());
        assertEquals("A10", seats.get(9).getSeatNumber());
        assertEquals("B1", seats.get(10).getSeatNumber());

        assertTrue(seats.stream()
                .allMatch(s -> "AVAILABLE".equals(s.getStatus())));
    }

    @Test
    void addShow_invalidMovieDuration() {
        Show input = show(null, 1L, 1L,
                LocalDateTime.now().plusDays(1), null);

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenReturn(movie(0));

        when(screenRepo.findById(1L))
                .thenReturn(Optional.of(screen(1L, 10)));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
    }

    @Test
    void addShow_overlappingShow() {
        LocalDateTime future = LocalDateTime.now().plusDays(1);

        Show input = show(null, 1L, 1L, future, null);
        Show existing = show(2L, 2L, 1L,
                future.plusMinutes(30), "ACTIVE");

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), anyLong()))
                .thenReturn(movie(120));

        when(screenRepo.findById(1L))
                .thenReturn(Optional.of(screen(1L, 50)));

        when(repo.findByScreenId(1L))
                .thenReturn(List.of(existing));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addShow(input));

        assertStatus(ex, HttpStatus.CONFLICT);
        verify(repo, never()).save(any());
    }

    @Test
    void addShow_cancelledExistingShowDoesNotConflict() {
        LocalDateTime future = LocalDateTime.now().plusDays(1);

        Show input = show(null, 1L, 1L, future, null);
        Show existing = show(2L, 2L, 1L,
                future.plusMinutes(30), "CANCELLED");

        when(rest.getForObject(anyString(),
                eq(MovieResponse.class), eq(1L)))
                .thenReturn(movie(120));

        when(screenRepo.findById(1L))
                .thenReturn(Optional.of(screen(1L, 10)));

        when(repo.findByScreenId(1L))
                .thenReturn(List.of(existing));

        when(repo.save(any(Show.class))).thenAnswer(inv -> {
            Show saved = inv.getArgument(0);
            saved.setShowId(10L);
            return saved;
        });

        when(seatRepo.saveAll(anyList()))
                .thenAnswer(inv -> inv.getArgument(0));

        assertDoesNotThrow(() -> service.addShow(input));
    }

    // SHOW UPDATE TESTS

    @Test
    void updateShow_success() {
        Show existing = show(1L, 1L, 1L,
                LocalDateTime.now().plusDays(1), "ACTIVE");

        Show update = new Show();
        update.setStatus("CANCELLED");

        when(repo.findById(1L)).thenReturn(Optional.of(existing));
        when(repo.save(any(Show.class))).thenAnswer(inv -> inv.getArgument(0));

        Show result = service.updateShow(1L, update);

        assertEquals("CANCELLED", result.getStatus());
    }

    @Test
    void updateShow_invalidStatus() {
        Show existing = show(1L, 1L, 1L,
                LocalDateTime.now().plusDays(1), "ACTIVE");

        Show update = new Show();
        update.setStatus("INVALID");

        when(repo.findById(1L)).thenReturn(Optional.of(existing));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateShow(1L, update));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
        verify(repo, never()).save(any());
    }

    // SEAT RETRIEVAL TESTS

    @Test
    void getSeats_success() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.findByShowIdOrderBySeatIdAsc(1L))
                .thenReturn(List.of(seat("A1", "AVAILABLE")));

        assertEquals(1, service.getSeats(1L).size());
    }

    @Test
    void getSeat_notFound() {
        when(seatRepo.findByShowIdAndSeatNumber(1L, "Z9"))
                .thenReturn(null);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getSeat(1L, "Z9"));

        assertStatus(ex, HttpStatus.NOT_FOUND);
    }

    // SEAT LOCKING TESTS

    @Test
    void lockSeat_success() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.lockSeat(eq(1L), eq("A1"), any(), any()))
                .thenReturn(1);

        when(seatRepo.findByShowIdAndSeatNumber(1L, "A1"))
                .thenReturn(seat("A1", "LOCKED"));

        Seat result = service.lockSeat(1L, "A1");

        assertEquals("LOCKED", result.getStatus());
    }

    @Test
    void lockSeat_alreadyBooked() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.lockSeat(eq(1L), eq("A1"), any(), any()))
                .thenReturn(0);

        when(seatRepo.findByShowIdAndSeatNumber(1L, "A1"))
                .thenReturn(seat("A1", "BOOKED"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.lockSeat(1L, "A1"));

        assertStatus(ex, HttpStatus.CONFLICT);
    }

    @Test
    void bookSeat_success() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.bookSeat(eq(1L), eq("A1"), any()))
                .thenReturn(1);

        when(seatRepo.findByShowIdAndSeatNumber(1L, "A1"))
                .thenReturn(seat("A1", "BOOKED"));

        assertEquals("BOOKED", service.bookSeat(1L, "A1").getStatus());
    }

    @Test
    void bookSeat_lockExpired() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.bookSeat(eq(1L), eq("A1"), any()))
                .thenReturn(0);

        Seat expired = seat("A1", "LOCKED");
        expired.setLockedUntil(LocalDateTime.now().minusMinutes(1));

        when(seatRepo.findByShowIdAndSeatNumber(1L, "A1"))
                .thenReturn(expired);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.bookSeat(1L, "A1"));

        assertStatus(ex, HttpStatus.CONFLICT);
    }

    @Test
    void releaseSeat_success() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.releaseSeat(1L, "A1")).thenReturn(1);

        when(seatRepo.findByShowIdAndSeatNumber(1L, "A1"))
                .thenReturn(seat("A1", "AVAILABLE"));

        assertEquals("AVAILABLE",
                service.releaseSeat(1L, "A1").getStatus());
    }

    @Test
    void releaseSeat_invalidState() {
        when(repo.findById(1L)).thenReturn(Optional.of(
                show(1L, 1L, 1L, LocalDateTime.now(), "ACTIVE")));

        when(seatRepo.releaseSeat(1L, "A1")).thenReturn(0);

        when(seatRepo.findByShowIdAndSeatNumber(1L, "A1"))
                .thenReturn(seat("A1", "AVAILABLE"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.releaseSeat(1L, "A1"));

        assertStatus(ex, HttpStatus.CONFLICT);
    }

    @Test
    void releaseExpiredLocks_returnsCount() {
        when(seatRepo.releaseExpiredLocks(any())).thenReturn(3);

        assertEquals(3, service.releaseExpiredLocks());

        verify(seatRepo).releaseExpiredLocks(any());
    }

    // LEGACY STATUS TESTS

    @Test
    void updateSeatStatus_invalidStatus() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateSeatStatus(1L, "A1", "INVALID"));

        assertStatus(ex, HttpStatus.BAD_REQUEST);
    }
}
