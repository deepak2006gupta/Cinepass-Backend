package com.movie.show;

import java.time.LocalDateTime;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SeatLockScheduler {

    @Autowired
    SeatRepository seatRepo;

    @Scheduled(fixedRate = 60000)
    @Transactional
    public void releaseExpiredSeats() {

        int released =
                seatRepo.releaseExpiredLocks(
                        LocalDateTime.now()
                );

        if (released > 0) {
            System.out.println(
                    "Released " + released +
                    " expired seat lock(s)."
            );
        }
    }
}