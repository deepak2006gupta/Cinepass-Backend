package com.movie.movie;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MovieReviewRepository extends JpaRepository<MovieReview, Long> {

    List<MovieReview> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    boolean existsByMovieIdAndUserId(Long movieId, Long userId);

    long countByMovieId(Long movieId);

    // null when the movie has no reviews yet
    @Query("SELECT AVG(r.rating) FROM MovieReview r WHERE r.movieId = :movieId")
    Double findAverageRating(@Param("movieId") Long movieId);

}
