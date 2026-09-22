package com.movie.movie;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MovieService {

    @Autowired
    MovieRepository repo;

    public List<Movie> getMovies(String genre, String language) {

        if (genre != null) {
            return repo.findByGenreIgnoreCase(genre);
        }
        if (language != null) {
            return repo.findByLanguageIgnoreCase(language);
        }
        return repo.findAll();
    }

    public Movie getMovie(Long id) {
        return repo.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Movie not found"));
    }

    public Movie addMovie(Movie movie) {

        if (movie.getTitle() == null || movie.getTitle().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "title is required");
        }
        movie.setMovieId(null);
        return repo.save(movie);
    }

    public Movie updateMovie(Long id, Movie movie) {

        Movie old = getMovie(id);

        if (movie.getTitle() != null) {
            old.setTitle(movie.getTitle());
        }
        if (movie.getGenre() != null) {
            old.setGenre(movie.getGenre());
        }
        if (movie.getLanguage() != null) {
            old.setLanguage(movie.getLanguage());
        }
        if (movie.getDuration() > 0) {
            old.setDuration(movie.getDuration());
        }
        if (movie.getRating() > 0) {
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

}
