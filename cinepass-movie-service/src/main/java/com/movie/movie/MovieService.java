package com.movie.movie;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MovieService {

    private final MovieRepository repo;

    public MovieService(MovieRepository repo) {
        this.repo = repo;
    }

    public List<Movie> getMovies(String genre, String language) {

        List<Movie> movies = repo.findAll();

        if (genre != null && !genre.isBlank()) {
            movies = movies.stream()
                    .filter(m -> m.getGenre() != null
                            && m.getGenre().equalsIgnoreCase(genre.trim()))
                    .toList();
        }

        if (language != null && !language.isBlank()) {
            movies = movies.stream()
                    .filter(m -> m.getLanguage() != null
                            && m.getLanguage().equalsIgnoreCase(language.trim()))
                    .toList();
        }

        return movies;
    }

    public Movie getMovie(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Movie not found"));
    }

    public Movie addMovie(Movie movie) {

        validateMovie(movie);

        movie.setMovieId(null);

        return repo.save(movie);
    }

    public Movie updateMovie(Long id, Movie movie) {

        Movie old = getMovie(id);

        if (movie.getTitle() != null) {
            if (movie.getTitle().isBlank()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Title cannot be blank");
            }
            old.setTitle(movie.getTitle().trim());
        }

        if (movie.getGenre() != null) {
            old.setGenre(movie.getGenre());
        }

        if (movie.getLanguage() != null) {
            old.setLanguage(movie.getLanguage());
        }

        if (movie.getDuration() != 0) {
            if (movie.getDuration() < 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Duration cannot be negative");
            }
            old.setDuration(movie.getDuration());
        }

        if (movie.getRating() != 0) {
            validateRating(movie.getRating());
            old.setRating(movie.getRating());
        }

        if (movie.getCast() != null) {
            old.setCast(movie.getCast());
        }

        if (movie.getDescription() != null) {
            old.setDescription(movie.getDescription());
        }

        return repo.save(old);
    }

    public String deleteMovie(Long id) {
        getMovie(id);
        repo.deleteById(id);
        return "Movie deleted";
    }

    private void validateMovie(Movie movie) {

        if (movie == null || movie.getTitle() == null
                || movie.getTitle().isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Title is required");
        }

        if (movie.getDuration() <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Duration must be positive");
        }

        validateRating(movie.getRating());

        movie.setTitle(movie.getTitle().trim());
    }

    private void validateRating(double rating) {
        if (rating < 0 || rating > 10) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Rating must be between 0 and 10");
        }
    }
}