package com.movie.booking;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

public interface BookingRepository extends JpaRepository<Booking, Long> {

    Booking findBySeatKey(String seatKey);

    List<Booking> findByUserId(Long userId);

}
