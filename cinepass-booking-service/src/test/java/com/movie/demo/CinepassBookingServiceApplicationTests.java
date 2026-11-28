package com.movie.demo;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import com.movie.booking.Booking;
import com.movie.booking.BookingController;
import com.movie.booking.BookingService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BookingControllerTest {

    @Mock
    BookingService service;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(
                new BookingController(service)).build();
    }

    private static Booking booking(Long id, Long userId, String status) {
        Booking b = new Booking();
        b.setBookingId(id);
        b.setUserId(userId);
        b.setShowId(1L);
        b.setSeatNumber("A1");
        b.setStatus(status);
        b.setSeatKey("1-A1");
        return b;
    }

    // ---------------- create ----------------

    @Test
    void createBooking_returns201_andHidesSeatKey() throws Exception {
        when(service.createBooking(10L, 1L, "A1"))
                .thenReturn(booking(500L, 10L, "CONFIRMED"));

        mvc.perform(post("/bookings")
                        .header("X-User-Id", "10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":1,\"seatNumber\":\"A1\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bookingId").value(500))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.seatNumber").value("A1"))
                .andExpect(jsonPath("$.seatKey").doesNotExist());

        verify(service).createBooking(10L, 1L, "A1");
    }

    @Test
    void createBooking_userIdComesFromHeader_notFromBody() throws Exception {
        when(service.createBooking(10L, 1L, "A1"))
                .thenReturn(booking(500L, 10L, "CONFIRMED"));

        mvc.perform(post("/bookings")
                        .header("X-User-Id", "10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":999,\"showId\":1,\"seatNumber\":\"A1\"}"))
                .andExpect(status().isCreated());

        verify(service).createBooking(10L, 1L, "A1");
    }

    @Test
    void createBooking_missingUserHeader_returns400() throws Exception {
        mvc.perform(post("/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":1,\"seatNumber\":\"A1\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createBooking_seatTaken_propagates409() throws Exception {
        when(service.createBooking(10L, 1L, "A1"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "Seat is already booked or locked"));

        mvc.perform(post("/bookings")
                        .header("X-User-Id", "10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":1,\"seatNumber\":\"A1\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void createBooking_validationError_propagates400() throws Exception {
        when(service.createBooking(10L, null, null))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "showId and seatNumber are required"));

        mvc.perform(post("/bookings")
                        .header("X-User-Id", "10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void createBooking_showServiceDown_propagates503() throws Exception {
        when(service.createBooking(10L, 1L, "A1"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Show Service unavailable"));

        mvc.perform(post("/bookings")
                        .header("X-User-Id", "10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showId\":1,\"seatNumber\":\"A1\"}"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void createBooking_malformedJson_returns400() throws Exception {
        mvc.perform(post("/bookings")
                        .header("X-User-Id", "10")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{bad"))
                .andExpect(status().isBadRequest());
    }

    // ---------------- get ----------------

    @Test
    void getBooking_passesIdUserAndRole() throws Exception {
        when(service.getBooking(5L, 10L, "CUSTOMER"))
                .thenReturn(booking(5L, 10L, "CONFIRMED"));

        mvc.perform(get("/bookings/5")
                        .header("X-User-Id", "10")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bookingId").value(5));

        verify(service).getBooking(5L, 10L, "CUSTOMER");
    }

    @Test
    void getBooking_missingRoleHeader_returns400() throws Exception {
        mvc.perform(get("/bookings/5")
                        .header("X-User-Id", "10"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void getBooking_notYours_propagates403() throws Exception {
        when(service.getBooking(5L, 99L, "CUSTOMER"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "This is not your booking"));

        mvc.perform(get("/bookings/5")
                        .header("X-User-Id", "99")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getBooking_notFound_propagates404() throws Exception {
        when(service.getBooking(5L, 10L, "CUSTOMER"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Booking not found"));

        mvc.perform(get("/bookings/5")
                        .header("X-User-Id", "10")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isNotFound());
    }

    // ---------------- cancel ----------------

    @Test
    void cancelBooking_returnsCancelledBooking() throws Exception {
        when(service.cancelBooking(5L, 10L, "CUSTOMER"))
                .thenReturn(booking(5L, 10L, "CANCELLED"));

        mvc.perform(delete("/bookings/5")
                        .header("X-User-Id", "10")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
    }

    @Test
    void cancelBooking_alreadyCancelled_propagates400() throws Exception {
        when(service.cancelBooking(5L, 10L, "CUSTOMER"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Booking is already cancelled"));

        mvc.perform(delete("/bookings/5")
                        .header("X-User-Id", "10")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void cancelBooking_showServiceDown_propagates503() throws Exception {
        when(service.cancelBooking(5L, 10L, "CUSTOMER"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "Unable to release seat with Show Service"));

        mvc.perform(delete("/bookings/5")
                        .header("X-User-Id", "10")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isServiceUnavailable());
    }

    @Test
    void cancelBooking_missingHeaders_returns400() throws Exception {
        mvc.perform(delete("/bookings/5"))
                .andExpect(status().isBadRequest());
    }

    // ---------------- user bookings ----------------

    @Test
    void getUserBookings_returnsList() throws Exception {
        when(service.getUserBookings(10L, 10L, "CUSTOMER"))
                .thenReturn(List.of(
                        booking(1L, 10L, "CONFIRMED"),
                        booking(2L, 10L, "CANCELLED")));

        mvc.perform(get("/bookings/user/10")
                        .header("X-User-Id", "10")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[1].status").value("CANCELLED"));
    }

    @Test
    void getUserBookings_otherUser_propagates403() throws Exception {
        when(service.getUserBookings(10L, 99L, "CUSTOMER"))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "You can only see your own bookings"));

        mvc.perform(get("/bookings/user/10")
                        .header("X-User-Id", "99")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());
    }

    @Test
    void getUserBookings_adminCanQueryAnyUser() throws Exception {
        when(service.getUserBookings(10L, 1L, "ADMIN"))
                .thenReturn(List.of(booking(1L, 10L, "CONFIRMED")));

        mvc.perform(get("/bookings/user/10")
                        .header("X-User-Id", "1")
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }
}