package com.movie.movie;

import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@CrossOrigin
public class MovieReviewController {

    @Autowired
    MovieReviewService service;

    // X-User-Id and X-User-Role are added by the API Gateway
    // after it validates the JWT.

    @PostMapping("/reviews")
    @ResponseStatus(HttpStatus.CREATED)
    public MovieReview addReview(@RequestHeader("X-User-Id") Long userId,
                                 @RequestBody MovieReview review) {
        return service.addReview(userId, review);
    }

    @GetMapping("/reviews/movie/{movieId}")
    public List<MovieReview> getReviews(@PathVariable Long movieId) {
        return service.getReviews(movieId);
    }

    @GetMapping("/reviews/movie/{movieId}/rating")
    public Map<String, Object> getRating(@PathVariable Long movieId) {
        return service.getRating(movieId);
    }

    @PutMapping("/reviews/{reviewId}")
    public MovieReview updateReview(@PathVariable Long reviewId,
                                    @RequestHeader("X-User-Id") Long userId,
                                    @RequestBody MovieReview review) {
        return service.updateReview(reviewId, userId, review);
    }

    @DeleteMapping("/reviews/{reviewId}")
    public String deleteReview(@PathVariable Long reviewId,
                               @RequestHeader("X-User-Id") Long userId,
                               @RequestHeader("X-User-Role") String role) {
        return service.deleteReview(reviewId, userId, role);
    }

}
