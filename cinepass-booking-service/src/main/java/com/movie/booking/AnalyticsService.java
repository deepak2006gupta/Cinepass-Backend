package com.movie.booking;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

@Service
public class AnalyticsService {

    @Autowired
    private BookingRepository repo;

    @Autowired
    private RestTemplate rest;

    // ---------------------------------------------------------
    // SUMMARY
    // ---------------------------------------------------------

    public Map<String, Object> getSummary() {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("totalBookings", repo.count());
        result.put("confirmedBookings", repo.countByStatus("CONFIRMED"));
        result.put("pendingBookings", repo.countByStatus("LOCKED"));
        result.put("cancelledBookings", repo.countByStatus("CANCELLED"));
        result.put("expiredBookings", repo.countByStatus("EXPIRED"));
        result.put("totalRevenue", confirmedRevenue());

        return result;
    }

    // ---------------------------------------------------------
    // TOTAL BOOKINGS
    // ---------------------------------------------------------

    public Map<String, Object> getTotalBookings() {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("totalBookings", repo.count());

        return result;
    }

    // ---------------------------------------------------------
    // REVENUE (confirmed bookings only)
    // ---------------------------------------------------------

    public Map<String, Object> getRevenue() {

        Map<String, Object> result = new LinkedHashMap<>();

        result.put("totalRevenue", confirmedRevenue());

        return result;
    }

    // ---------------------------------------------------------
    // POPULAR MOVIES
    //
    // Bookings only store showId, so:
    // 1. count confirmed bookings per show (database query)
    // 2. ask Show Service for each show's movieId
    // 3. ask Movie Service for the title
    // ---------------------------------------------------------

    public List<Map<String, Object>> getPopularMovies(int limit) {

        if (limit < 1 || limit > 50) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "limit must be between 1 and 50"
            );
        }

        Map<Long, Long> bookingsPerMovie = new HashMap<>();

        for (Object[] row : repo.countConfirmedByShow()) {

            Long showId = ((Number) row[0]).longValue();
            long count = ((Number) row[1]).longValue();

            Long movieId = findMovieIdOfShow(showId);

            if (movieId != null) {
                bookingsPerMovie.merge(movieId, count, Long::sum);
            }
        }

        List<Map.Entry<Long, Long>> sorted =
                new ArrayList<>(bookingsPerMovie.entrySet());

        sorted.sort(
                Map.Entry.<Long, Long>comparingByValue().reversed()
        );

        List<Map<String, Object>> result = new ArrayList<>();

        for (Map.Entry<Long, Long> entry : sorted) {

            if (result.size() >= limit) {
                break;
            }

            Map<String, Object> item = new LinkedHashMap<>();

            item.put("movieId", entry.getKey());
            item.put("title", findMovieTitle(entry.getKey()));
            item.put("totalBookings", entry.getValue());

            result.add(item);
        }

        return result;
    }

    // ---------------------------------------------------------
    // DAILY BOOKINGS (confirmed, last N days including today)
    // ---------------------------------------------------------

    public List<Map<String, Object>> getDailyBookings(int days) {

        if (days < 1 || days > 365) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "days must be between 1 and 365"
            );
        }

        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(days - 1L);

        Map<LocalDate, Long> counts = new HashMap<>();

        for (Object[] row : repo.findConfirmedSince(start.atStartOfDay())) {

            LocalDateTime bookedAt = (LocalDateTime) row[0];

            if (bookedAt != null) {
                counts.merge(bookedAt.toLocalDate(), 1L, Long::sum);
            }
        }

        List<Map<String, Object>> result = new ArrayList<>();

        for (LocalDate day = start; !day.isAfter(today); day = day.plusDays(1)) {

            Map<String, Object> item = new LinkedHashMap<>();

            item.put("date", day.toString());
            item.put("bookings", counts.getOrDefault(day, 0L));

            result.add(item);
        }

        return result;
    }

    // ---------------------------------------------------------
    // MONTHLY REVENUE (confirmed, last N months including this one)
    // ---------------------------------------------------------

    public List<Map<String, Object>> getMonthlyRevenue(int months) {

        if (months < 1 || months > 36) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "months must be between 1 and 36"
            );
        }

        YearMonth thisMonth = YearMonth.now();
        YearMonth first = thisMonth.minusMonths(months - 1L);

        Map<YearMonth, Double> revenue = new HashMap<>();
        Map<YearMonth, Long> counts = new HashMap<>();

        for (Object[] row : repo.findConfirmedSince(first.atDay(1).atStartOfDay())) {

            LocalDateTime bookedAt = (LocalDateTime) row[0];

            if (bookedAt == null) {
                continue;
            }

            double amount = 0.0;

            if (row[1] instanceof Number) {
                amount = ((Number) row[1]).doubleValue();
            }

            YearMonth month = YearMonth.from(bookedAt);

            revenue.merge(month, amount, Double::sum);
            counts.merge(month, 1L, Long::sum);
        }

        List<Map<String, Object>> result = new ArrayList<>();

        for (YearMonth m = first; !m.isAfter(thisMonth); m = m.plusMonths(1)) {

            Map<String, Object> item = new LinkedHashMap<>();

            item.put("month", m.toString());
            item.put("revenue", round2(revenue.getOrDefault(m, 0.0)));
            item.put("bookings", counts.getOrDefault(m, 0L));

            result.add(item);
        }

        return result;
    }

    // ---------------------------------------------------------
    // HELPERS
    // ---------------------------------------------------------

    private double confirmedRevenue() {

        Double total = repo.sumConfirmedRevenue();

        return total == null ? 0.0 : round2(total);
    }

    private double round2(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    private Long findMovieIdOfShow(Long showId) {

        try {

            Map<?, ?> show =
                    rest.getForObject(
                            "http://show-service/shows/{id}",
                            Map.class,
                            showId
                    );

            if (show != null && show.get("movieId") instanceof Number) {
                return ((Number) show.get("movieId")).longValue();
            }

            return null;

        } catch (HttpClientErrorException.NotFound e) {

            return null;

        } catch (RestClientException | IllegalStateException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Show Service unavailable"
            );
        }
    }

    private String findMovieTitle(Long movieId) {

        try {

            Map<?, ?> movie =
                    rest.getForObject(
                            "http://movie-service/movies/{id}",
                            Map.class,
                            movieId
                    );

            if (movie != null && movie.get("title") != null) {
                return movie.get("title").toString();
            }

            return "Unknown";

        } catch (HttpClientErrorException.NotFound e) {

            return "Unknown";

        } catch (RestClientException | IllegalStateException e) {

            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Movie Service unavailable"
            );
        }
    }
}
