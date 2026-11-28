package com.movie.booking;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Booking findBySeatKey(String seatKey);

    List<Booking> findByUserId(Long userId);

    List<Booking> findByStatusAndExpiresAtLessThanEqual(
            String status,
            LocalDateTime time
    );

    long countByStatus(String status);

    // ---------------------------------------------------------
    // ATOMIC STATUS CHANGES
    // Each query changes the booking only if it is still LOCKED,
    // so a confirm and an expiry can never both succeed.
    // ---------------------------------------------------------

    @Transactional
    @Modifying
    @Query("""
            UPDATE Booking b
            SET b.status = 'CONFIRMED',
                b.updatedAt = :now
            WHERE b.bookingId = :id
              AND b.status = 'LOCKED'
            """)
    int confirmIfLocked(
            @Param("id") Long id,
            @Param("now") LocalDateTime now
    );

    @Transactional
    @Modifying
    @Query("""
            UPDATE Booking b
            SET b.status = 'EXPIRED',
                b.seatKey = NULL,
                b.updatedAt = :now
            WHERE b.bookingId = :id
              AND b.status = 'LOCKED'
              AND b.expiresAt IS NOT NULL
              AND b.expiresAt <= :now
            """)
    int expireIfDue(
            @Param("id") Long id,
            @Param("now") LocalDateTime now
    );

    @Transactional
    @Modifying
    @Query("""
            UPDATE Booking b
            SET b.status = :status,
                b.seatKey = NULL,
                b.updatedAt = :now
            WHERE b.bookingId = :id
              AND b.status = 'LOCKED'
            """)
    int closeIfLocked(
            @Param("id") Long id,
            @Param("status") String status,
            @Param("now") LocalDateTime now
    );

    // ---------------------------------------------------------
    // ANALYTICS
    // ---------------------------------------------------------

    // null when there are no confirmed bookings
    @Query("""
            SELECT SUM(b.totalAmount)
            FROM Booking b
            WHERE b.status = 'CONFIRMED'
            """)
    Double sumConfirmedRevenue();

    // one row per show: [showId, number of confirmed bookings]
    @Query("""
            SELECT b.showId, COUNT(b)
            FROM Booking b
            WHERE b.status = 'CONFIRMED'
            GROUP BY b.showId
            """)
    List<Object[]> countConfirmedByShow();

    // one row per booking: [bookedAt, totalAmount]
    @Query("""
            SELECT b.bookedAt, b.totalAmount
            FROM Booking b
            WHERE b.status = 'CONFIRMED'
              AND b.bookedAt >= :from
            """)
    List<Object[]> findConfirmedSince(
            @Param("from") LocalDateTime from
    );

}
