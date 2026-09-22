package com.movie.show;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SeatRepository extends JpaRepository<Seat, Long> {

    List<Seat> findByShowIdOrderBySeatIdAsc(Long showId);

    Seat findByShowIdAndSeatNumber(
            Long showId,
            String seatNumber
    );

    // ---------------------------------------------------------
    // ATOMIC SEAT LOCKING
    // ---------------------------------------------------------

    @Modifying
    @Query("""
            UPDATE Seat s
            SET s.status = 'LOCKED',
                s.lockedUntil = :lockedUntil
            WHERE s.showId = :showId
              AND s.seatNumber = :seatNumber
              AND (
                    s.status = 'AVAILABLE'
                    OR (
                        s.status = 'LOCKED'
                        AND s.lockedUntil IS NOT NULL
                        AND s.lockedUntil <= :now
                    )
                  )
            """)
    int lockSeat(
            @Param("showId") Long showId,
            @Param("seatNumber") String seatNumber,
            @Param("now") LocalDateTime now,
            @Param("lockedUntil") LocalDateTime lockedUntil
    );

    // ---------------------------------------------------------
    // ATOMIC SEAT BOOKING
    // ---------------------------------------------------------

    @Modifying
    @Query("""
            UPDATE Seat s
            SET s.status = 'BOOKED',
                s.lockedUntil = NULL
            WHERE s.showId = :showId
              AND s.seatNumber = :seatNumber
              AND s.status = 'LOCKED'
              AND s.lockedUntil IS NOT NULL
              AND s.lockedUntil > :now
            """)
    int bookSeat(
            @Param("showId") Long showId,
            @Param("seatNumber") String seatNumber,
            @Param("now") LocalDateTime now
    );

    // ---------------------------------------------------------
    // ATOMIC SEAT RELEASE
    // ---------------------------------------------------------
    // Supports:
    // LOCKED -> AVAILABLE
    // BOOKED  -> AVAILABLE
    // ---------------------------------------------------------

    @Modifying
    @Query("""
            UPDATE Seat s
            SET s.status = 'AVAILABLE',
                s.lockedUntil = NULL
            WHERE s.showId = :showId
              AND s.seatNumber = :seatNumber
              AND s.status IN ('LOCKED', 'BOOKED')
            """)
    int releaseSeat(
            @Param("showId") Long showId,
            @Param("seatNumber") String seatNumber
    );

    // ---------------------------------------------------------
    // RELEASE EXPIRED LOCKS
    // ---------------------------------------------------------

    @Modifying
    @Query("""
            UPDATE Seat s
            SET s.status = 'AVAILABLE',
                s.lockedUntil = NULL
            WHERE s.status = 'LOCKED'
              AND s.lockedUntil IS NOT NULL
              AND s.lockedUntil <= :now
            """)
    int releaseExpiredLocks(
            @Param("now") LocalDateTime now
    );
}