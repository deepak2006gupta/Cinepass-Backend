package com.movie.booking;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@CrossOrigin
public class AnalyticsController {

    private final AnalyticsService service;

    public AnalyticsController(AnalyticsService service) {
        this.service = service;
    }

    // X-User-Role is added by the API Gateway after it validates the JWT.
    // The gateway already blocks non-admins; this is a second check.

    @GetMapping("/admin/analytics/summary")
    public Map<String, Object> summary(
            @RequestHeader("X-User-Role") String role) {

        requireAdmin(role);

        return service.getSummary();
    }

    @GetMapping("/admin/analytics/total-bookings")
    public Map<String, Object> totalBookings(
            @RequestHeader("X-User-Role") String role) {

        requireAdmin(role);

        return service.getTotalBookings();
    }

    @GetMapping("/admin/analytics/revenue")
    public Map<String, Object> revenue(
            @RequestHeader("X-User-Role") String role) {

        requireAdmin(role);

        return service.getRevenue();
    }

    @GetMapping("/admin/analytics/popular-movies")
    public List<Map<String, Object>> popularMovies(
            @RequestParam(defaultValue = "5") int limit,
            @RequestHeader("X-User-Role") String role) {

        requireAdmin(role);

        return service.getPopularMovies(limit);
    }

    @GetMapping("/admin/analytics/daily-bookings")
    public List<Map<String, Object>> dailyBookings(
            @RequestParam(defaultValue = "7") int days,
            @RequestHeader("X-User-Role") String role) {

        requireAdmin(role);

        return service.getDailyBookings(days);
    }

    @GetMapping("/admin/analytics/monthly-revenue")
    public List<Map<String, Object>> monthlyRevenue(
            @RequestParam(defaultValue = "6") int months,
            @RequestHeader("X-User-Role") String role) {

        requireAdmin(role);

        return service.getMonthlyRevenue(months);
    }

    private void requireAdmin(String role) {

        if (role == null || !"ADMIN".equalsIgnoreCase(role)) {

            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Admin access required"
            );
        }
    }
}
