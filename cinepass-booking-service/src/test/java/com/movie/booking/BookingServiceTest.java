
package com.movie.booking;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestTemplate;

@ExtendWith(MockitoExtension.class)
class BookingServiceTest {

    @Test
    void returnsTicketForConfirmedBooking() {
        Booking booking = new Booking();
        booking.setBookingId(12L);
        booking.setUserId(1L);
        booking.setShowId(4L);
        booking.setSeatNumber("A1");
        booking.setStatus("CONFIRMED");
        booking.setBookedAt(java.time.LocalDateTime.of(2026, 1, 1, 12, 0));
        when(repo.findById(12L)).thenReturn(Optional.of(booking));

        BookingTicket ticket = service.getTicket(12L, 1L, "USER");
        assertEquals("CP-12", ticket.ticketReference());
        assertEquals(4L, ticket.showId());
        assertEquals("A1", ticket.seatNumber());
        assertEquals(booking.getBookedAt(), ticket.bookedAt());
    }

    @Test
    void rejectsTicketForCancelledBooking() {
        Booking booking = new Booking();
        booking.setUserId(1L);
        booking.setStatus("CANCELLED");
        when(repo.findById(12L)).thenReturn(Optional.of(booking));
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> service.getTicket(12L, 1L, "USER"));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
    }

    @Mock
    private BookingRepository repo;

    @Mock
    private RestTemplate rest;

    @Spy
    @InjectMocks
    private BookingService service;

    private void mockAvailableSeat() {

        when(rest.getForObject(
                eq("http://show-service/shows/{id}"),
                eq(Map.class), eq(1L)))
                .thenReturn(Map.of("status", "ACTIVE"));

        when(rest.getForObject(
                eq("http://show-service/shows/{id}/seats/{seat}"),
                eq(Map.class), eq(1L), eq("A1")))
                .thenReturn(Map.of("status", "AVAILABLE"));
    }

    private void mockSave() {

        when(repo.saveAndFlush(any(Booking.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        when(repo.save(any(Booking.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createBookingSuccessfully() {

        mockAvailableSeat();
        mockSave();

        Booking result = service.createBooking(1L, 1L, "A1");

        assertEquals("CONFIRMED", result.getStatus());
        assertEquals(1L, result.getUserId());
        assertEquals(1L, result.getShowId());

        verify(rest).put(
                contains("/lock"), isNull(), eq(1L), eq("A1"));

        verify(rest).put(
                contains("/book"), isNull(), eq(1L), eq("A1"));
    }

    @Test
    void createBookingRejectsNullUser() {

        assertThrows(ResponseStatusException.class,
                () -> service.createBooking(null, 1L, "A1"));

        verifyNoInteractions(rest);
    }

    @Test
    void createBookingRejectsInvalidSeat() {

        assertThrows(ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, " "));

        verifyNoInteractions(rest);
    }

    @Test
    void createBookingWhenShowServiceIsDown() {

        when(rest.getForObject(
                eq("http://show-service/shows/{id}"),
                eq(Map.class), eq(1L)))
                .thenThrow(new ResourceAccessException("Service unavailable"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, "A1"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }

    @Test
    void createBookingWhenSeatIsAlreadyLocked() {

        mockAvailableSeat();

        HttpClientErrorException conflict =
                HttpClientErrorException.create(
                        HttpStatus.CONFLICT,
                        "Conflict",
                        HttpHeaders.EMPTY,
                        new byte[0],
                        null);

        doThrow(conflict).when(rest).put(
                contains("/lock"), isNull(), eq(1L), eq("A1"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, "A1"));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());

        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void createBookingWhenPaymentFails() {

        mockAvailableSeat();
        mockSave();

        doReturn(false).when(service).processPayment(any(Booking.class));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, "A1"));

        assertEquals(HttpStatus.PAYMENT_REQUIRED, ex.getStatusCode());

        verify(rest).put(
                contains("/release"), isNull(), eq(1L), eq("A1"));

        verify(repo).save(argThat(
                booking -> "CANCELLED".equals(booking.getStatus())
                        && booking.getSeatKey() == null));
    }

    @Test
    void createBookingWhenPaymentAndSeatReleaseFail() {

        mockAvailableSeat();
        mockSave();

        doReturn(false).when(service).processPayment(any(Booking.class));

        doAnswer(invocation -> {
            String url = invocation.getArgument(0);

            if (url.contains("/release")) {
                throw new ResourceAccessException("Service unavailable");
            }

            return null;
        }).when(rest).put(anyString(), isNull(), any(), any());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, "A1"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());

        verify(repo).save(argThat(
                booking -> "RECOVERY_REQUIRED".equals(booking.getStatus())
                        && booking.getSeatKey() != null));
    }

    @Test
    void createBookingWhenSeatConfirmationFails() {

        mockAvailableSeat();
        mockSave();

        doAnswer(invocation -> {
            String url = invocation.getArgument(0);

            if (url.contains("/book")) {
                throw new ResourceAccessException("Service unavailable");
            }

            return null;
        }).when(rest).put(anyString(), isNull(), any(), any());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, "A1"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());

        verify(rest).put(
                contains("/release"), isNull(), eq(1L), eq("A1"));

        ArgumentCaptor<Booking> captor =
                ArgumentCaptor.forClass(Booking.class);

        verify(repo, times(2)).save(captor.capture());

        Booking finalSavedBooking =
                captor.getAllValues().get(1);

        assertEquals("CANCELLED", finalSavedBooking.getStatus());
        assertNull(finalSavedBooking.getSeatKey());
    }

    @Test
    void createBookingWhenConfirmationAndReleaseFail() {

        mockAvailableSeat();
        mockSave();

        doAnswer(invocation -> {
            String url = invocation.getArgument(0);

            if (url.contains("/book") || url.contains("/release")) {
                throw new ResourceAccessException("Service unavailable");
            }

            return null;
        }).when(rest).put(anyString(), isNull(), any(), any());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.createBooking(1L, 1L, "A1"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());

        ArgumentCaptor<Booking> captor =
                ArgumentCaptor.forClass(Booking.class);

        verify(repo, times(2)).save(captor.capture());

        Booking finalSavedBooking =
                captor.getAllValues().get(1);

        assertEquals("RECOVERY_REQUIRED", finalSavedBooking.getStatus());
        assertNotNull(finalSavedBooking.getSeatKey());
    }

    @Test
    void getBookingSuccessfully() {

        Booking booking = new Booking();
        booking.setUserId(1L);

        when(repo.findById(1L)).thenReturn(Optional.of(booking));

        assertNotNull(service.getBooking(1L, 1L, "CUSTOMER"));
    }

    @Test
    void getBookingRejectsAnotherUser() {

        Booking booking = new Booking();
        booking.setUserId(2L);

        when(repo.findById(1L)).thenReturn(Optional.of(booking));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getBooking(1L, 1L, "CUSTOMER"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
    }

    @Test
    void getBookingAllowsAdmin() {

        Booking booking = new Booking();
        booking.setUserId(2L);

        when(repo.findById(1L)).thenReturn(Optional.of(booking));

        assertNotNull(service.getBooking(1L, 1L, "ADMIN"));
    }

    @Test
    void getBookingWhenNotFound() {

        when(repo.findById(99L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getBooking(99L, 1L, "CUSTOMER"));

        assertEquals(HttpStatus.NOT_FOUND, ex.getStatusCode());
    }

    @Test
    void getUserBookingsSuccessfully() {

        when(repo.findByUserId(1L)).thenReturn(List.of(new Booking()));

        assertEquals(1,
                service.getUserBookings(1L, 1L, "CUSTOMER").size());
    }

    @Test
    void getUserBookingsRejectsAnotherUser() {

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getUserBookings(2L, 1L, "CUSTOMER"));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());

        verify(repo, never()).findByUserId(anyLong());
    }

    @Test
    void getUserBookingsAllowsAdmin() {

        when(repo.findByUserId(2L)).thenReturn(List.of(new Booking()));

        assertEquals(1,
                service.getUserBookings(2L, 1L, "ADMIN").size());
    }

    @Test
    void cancelBookingSuccessfully() {

        Booking booking = new Booking();
        booking.setUserId(1L);
        booking.setShowId(1L);
        booking.setSeatNumber("A1");
        booking.setStatus("CONFIRMED");

        when(repo.findById(1L)).thenReturn(Optional.of(booking));
        when(repo.save(any(Booking.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        Booking result = service.cancelBooking(1L, 1L, "CUSTOMER");

        assertEquals("CANCELLED", result.getStatus());
        assertNull(result.getSeatKey());

        verify(rest).put(
                contains("/release"), isNull(), eq(1L), eq("A1"));
    }

    @Test
    void cancelBookingWhenAlreadyCancelled() {

        Booking booking = new Booking();
        booking.setUserId(1L);
        booking.setStatus("CANCELLED");

        when(repo.findById(1L)).thenReturn(Optional.of(booking));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.cancelBooking(1L, 1L, "CUSTOMER"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());

        verifyNoInteractions(rest);
    }

    @Test
    void cancelBookingWhenShowServiceIsDown() {

        Booking booking = new Booking();
        booking.setUserId(1L);
        booking.setShowId(1L);
        booking.setSeatNumber("A1");
        booking.setStatus("CONFIRMED");

        when(repo.findById(1L)).thenReturn(Optional.of(booking));

        doThrow(new ResourceAccessException("Service unavailable"))
                .when(rest).put(
                        contains("/release"), isNull(), eq(1L), eq("A1"));

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.cancelBooking(1L, 1L, "CUSTOMER"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());

        verify(repo, never()).save(any(Booking.class));
    }
}
