package com.movie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.lang.reflect.Method;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;

import com.movie.show.SeatLockScheduler;
import com.movie.show.SeatRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SeatLockSchedulerTest {

    @Mock
    SeatRepository seatRepo;

    @InjectMocks
    SeatLockScheduler scheduler;

    @Test
    void releaseExpiredSeats_callsRepositoryWithCurrentTime() {
        when(seatRepo.releaseExpiredLocks(any())).thenReturn(3);
        LocalDateTime before = LocalDateTime.now();

        scheduler.releaseExpiredSeats();

        LocalDateTime after = LocalDateTime.now();
        ArgumentCaptor<LocalDateTime> captor =
                ArgumentCaptor.forClass(LocalDateTime.class);

        verify(seatRepo).releaseExpiredLocks(captor.capture());

        assertTrue(
                !captor.getValue().isBefore(before)
                        && !captor.getValue().isAfter(after));
    }

    @Test
    void releaseExpiredSeats_noExpiredSeats_stillRunsWithoutError() {
        when(seatRepo.releaseExpiredLocks(any())).thenReturn(0);

        scheduler.releaseExpiredSeats();

        verify(seatRepo, times(1)).releaseExpiredLocks(any());
    }

    @Test
    void releaseExpiredSeats_canBeCalledRepeatedly() {
        when(seatRepo.releaseExpiredLocks(any())).thenReturn(1, 0, 2);

        scheduler.releaseExpiredSeats();
        scheduler.releaseExpiredSeats();
        scheduler.releaseExpiredSeats();

        verify(seatRepo, times(3)).releaseExpiredLocks(any());
    }

    @Test
    void releaseExpiredSeats_isScheduledEveryMinute() throws Exception {
        Method m = SeatLockScheduler.class.getMethod("releaseExpiredSeats");

        Scheduled scheduled = m.getAnnotation(Scheduled.class);

        assertNotNull(scheduled, "method must be @Scheduled");
        assertEquals(60000L, scheduled.fixedRate());
    }

    @Test
    void releaseExpiredSeats_runsInsideATransaction() throws Exception {
        Method m = SeatLockScheduler.class.getMethod("releaseExpiredSeats");

        assertNotNull(
                m.getAnnotation(Transactional.class),
                "@Modifying query needs a transaction");
    }
}