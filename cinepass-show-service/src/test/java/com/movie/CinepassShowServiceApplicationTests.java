package com.movie;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import com.movie.show.Seat;
import com.movie.show.Show;
import com.movie.show.ShowController;
import com.movie.show.ShowService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ShowControllerTest {

    @Mock
    ShowService service;

    @InjectMocks
    ShowController controller;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static Show show(Long id, Long movieId) {
        Show s = new Show();
        s.setShowId(id);
        s.setMovieId(movieId);
        s.setScreenId(1L);
        s.setPrice(250);
        s.setStatus("ACTIVE");
        return s;
    }

    private static Seat seat(String number, String status) {
        Seat s = new Seat();
        s.setSeatId(1L);
        s.setShowId(1L);
        s.setSeatNumber(number);
        s.setStatus(status);
        return s;
    }

    private static ResponseStatusException conflict(String msg) {
        return new ResponseStatusException(HttpStatus.CONFLICT, msg);
    }

    private static ResponseStatusException notFound(String msg) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, msg);
    }

    @Test
    void getShows_all() throws Exception {
        when(service.getShows(null)).thenReturn(List.of(show(1L, 1L), show(2L, 2L)));

        mvc.perform(get("/shows"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void getShows_filteredByMovieId() throws Exception {
        when(service.getShows(7L)).thenReturn(List.of(show(1L, 7L)));

        mvc.perform(get("/shows").param("movieId", "7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].movieId").value(7));

        verify(service).getShows(7L);
    }

    @Test
    void getShows_nonNumericMovieId_returns400() throws Exception {
        mvc.perform(get("/shows").param("movieId", "abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getShow_found() throws Exception {
        when(service.getShow(1L)).thenReturn(show(1L, 3L));

        mvc.perform(get("/shows/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showId").value(1))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void getShow_notFound() throws Exception {
        when(service.getShow(9L)).thenThrow(notFound("Show not found"));

        mvc.perform(get("/shows/9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void addShow_returnsCreatedShow() throws Exception {
        when(service.addShow(any(Show.class))).thenReturn(show(100L, 1L));

        mvc.perform(post("/shows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieId\":1,\"screenId\":1,\"price\":250}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.showId").value(100));
    }

    @Test
    void addShow_overlap_propagates409() throws Exception {
        when(service.addShow(any(Show.class)))
                .thenThrow(conflict("Show overlaps with an existing show on this screen"));

        mvc.perform(post("/shows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieId\":1,\"screenId\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void addShow_badRequestPropagates400() throws Exception {
        when(service.addShow(any(Show.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "movieId, screenId and showTime are required"));

        mvc.perform(post("/shows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addShow_malformedJson_returns400() throws Exception {
        mvc.perform(post("/shows")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateShow_returnsUpdated() throws Exception {
        Show updated = show(1L, 1L);
        updated.setStatus("CANCELLED");

        when(service.updateShow(eq(1L), any(Show.class))).thenReturn(updated);

        mvc.perform(put("/shows/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void updateShow_invalidStatus_propagates400() throws Exception {
        when(service.updateShow(eq(1L), any(Show.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "status must be ACTIVE or CANCELLED"));

        mvc.perform(put("/shows/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"X\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getSeats_returnsSeatMap() throws Exception {
        when(service.getSeats(1L))
                .thenReturn(List.of(seat("A1", "AVAILABLE"), seat("A2", "BOOKED")));

        mvc.perform(get("/shows/1/seats"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].status").value("BOOKED"));
    }

    @Test
    void getSeats_unknownShow_404() throws Exception {
        when(service.getSeats(9L)).thenThrow(notFound("Show not found"));

        mvc.perform(get("/shows/9/seats"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getSeat_found() throws Exception {
        when(service.getSeat(1L, "A1")).thenReturn(seat("A1", "AVAILABLE"));

        mvc.perform(get("/shows/1/seats/A1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seatNumber").value("A1"));
    }

    @Test
    void getSeat_notFound() throws Exception {
        when(service.getSeat(1L, "Z9")).thenThrow(notFound("Seat not found"));

        mvc.perform(get("/shows/1/seats/Z9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void lockSeat_success() throws Exception {
        when(service.lockSeat(1L, "A1")).thenReturn(seat("A1", "LOCKED"));

        mvc.perform(put("/shows/1/seats/A1/lock"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOCKED"));
    }

    @Test
    void lockSeat_alreadyLocked_409() throws Exception {
        when(service.lockSeat(1L, "A1"))
                .thenThrow(conflict("Seat is already locked"));

        mvc.perform(put("/shows/1/seats/A1/lock"))
                .andExpect(status().isConflict());
    }

    @Test
    void bookSeat_success() throws Exception {
        when(service.bookSeat(1L, "A1")).thenReturn(seat("A1", "BOOKED"));

        mvc.perform(put("/shows/1/seats/A1/book"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("BOOKED"));
    }

    @Test
    void bookSeat_lockExpired_409() throws Exception {
        when(service.bookSeat(1L, "A1"))
                .thenThrow(conflict("Seat lock has expired"));

        mvc.perform(put("/shows/1/seats/A1/book"))
                .andExpect(status().isConflict());
    }

    @Test
    void releaseSeat_success() throws Exception {
        when(service.releaseSeat(1L, "A1")).thenReturn(seat("A1", "AVAILABLE"));

        mvc.perform(put("/shows/1/seats/A1/release"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"));
    }

    @Test
    void releaseSeat_wrongState_409() throws Exception {
        when(service.releaseSeat(1L, "A1"))
                .thenThrow(conflict("Seat cannot be released in its current state: AVAILABLE"));

        mvc.perform(put("/shows/1/seats/A1/release"))
                .andExpect(status().isConflict());
    }

    @Test
    void updateSeatStatus_passesStatusParam() throws Exception {
        when(service.updateSeatStatus(1L, "A1", "LOCKED"))
                .thenReturn(seat("A1", "LOCKED"));

        mvc.perform(put("/shows/1/seats/A1").param("status", "LOCKED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("LOCKED"));

        verify(service).updateSeatStatus(1L, "A1", "LOCKED");
    }

    @Test
    void updateSeatStatus_missingStatusParam_returns400() throws Exception {
        mvc.perform(put("/shows/1/seats/A1"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void updateSeatStatus_invalidStatus_propagates400() throws Exception {
        when(service.updateSeatStatus(1L, "A1", "FOO"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "status must be AVAILABLE, LOCKED or BOOKED"));

        mvc.perform(put("/shows/1/seats/A1").param("status", "FOO"))
                .andExpect(status().isBadRequest());
    }
}