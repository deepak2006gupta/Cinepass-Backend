package com.movie.movie;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MovieReviewService {

    private static final int MAX_COMMENT_LENGTH = 1000;

    @Autowired
    MovieReviewRepository reviewRepo;

    @Autowired
    MovieRepository movieRepo;

    // ---------------- add review ----------------

    public MovieReview addReview(Long userId, MovieReview request) {

        if (userId == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "User ID is required");
        }
        if (request.getMovieId() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "movieId is required");
        }

        validateRating(request.getRating());
        String comment = cleanComment(request.getComment());

        checkMovieExists(request.getMovieId());

        if (reviewRepo.existsByMovieIdAndUserId(request.getMovieId(), userId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have already reviewed this movie");
        }

        MovieReview review = new MovieReview();
        review.setMovieId(request.getMovieId());
        review.setUserId(userId);
        review.setRating(request.getRating());
        review.setComment(comment);
        review.setCreatedAt(LocalDateTime.now());
        review.setUpdatedAt(LocalDateTime.now());

        try {
            return reviewRepo.save(review);
        } catch (DataIntegrityViolationException e) {
            // two requests from the same user at the same moment
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "You have already reviewed this movie");
        }
    }

    // ---------------- read reviews ----------------

    public List<MovieReview> getReviews(Long movieId) {
        checkMovieExists(movieId);
        return reviewRepo.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    public Map<String, Object> getRating(Long movieId) {

        checkMovieExists(movieId);

        Double average = reviewRepo.findAverageRating(movieId);
        long total = reviewRepo.countByMovieId(movieId);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("movieId", movieId);
        result.put("averageRating",
                average == null ? 0.0 : Math.round(average * 100.0) / 100.0);
        result.put("totalReviews", total);
        return result;
    }

    // ---------------- update review (owner only) ----------------

    public MovieReview updateReview(Long reviewId, Long userId, MovieReview request) {

        MovieReview review = getReview(reviewId);

        if (!review.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only edit your own review");
        }

        // rating 0 = not provided (same rule as Movie update)
        if (request.getRating() != 0) {
            validateRating(request.getRating());
            review.setRating(request.getRating());
        }
        if (request.getComment() != null) {
            review.setComment(cleanComment(request.getComment()));
        }

        review.setUpdatedAt(LocalDateTime.now());
        return reviewRepo.save(review);
    }

    // ---------------- delete review (owner or admin) ----------------

    public String deleteReview(Long reviewId, Long userId, String role) {

        MovieReview review = getReview(reviewId);

        if (!"ADMIN".equalsIgnoreCase(role) && !review.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "You can only delete your own review");
        }

        reviewRepo.deleteById(reviewId);
        return "Review deleted";
    }

    // ---------------- helpers ----------------

    private MovieReview getReview(Long reviewId) {
        return reviewRepo.findById(reviewId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review not found"));
    }

    private void checkMovieExists(Long movieId) {
        if (!movieRepo.existsById(movieId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Movie not found");
        }
    }

    private void validateRating(int rating) {
        if (rating < 1 || rating > 5) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "rating must be between 1 and 5");
        }
    }

    private String cleanComment(String comment) {

        if (comment == null) {
            return null;
        }

        String trimmed = comment.trim();

        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_COMMENT_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "comment must be at most " + MAX_COMMENT_LENGTH + " characters");
        }
        return trimmed;
    }
}
