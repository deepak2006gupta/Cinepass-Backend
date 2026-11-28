package com.movie.demo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import com.movie.movie.Movie;
import com.movie.movie.MovieRepository;
import com.movie.movie.MovieService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MovieServiceTest {

    @Mock
    MovieRepository repo;

    @InjectMocks
    MovieService service;

    private static Movie movie(Long id, String title) {
        Movie m = new Movie();
        m.setMovieId(id);
        m.setTitle(title);
        m.setGenre("Action");
        m.setLanguage("English");
        m.setDuration(120);
        m.setRating(8.0);
        m.setCast("A, B");
        m.setDescription("desc");
        return m;
    }

    private static void assertStatus(
            ResponseStatusException ex, int status, String reason) {
        assertEquals(status, ex.getStatusCode().value());
        assertEquals(reason, ex.getReason());
    }

    @Test
    void getMovies_noFilters_returnsAll() {
        List<Movie> all = List.of(
                movie(1L, "A"),
                movie(2L, "B"));

        when(repo.findAll()).thenReturn(all);

        assertSame(all, service.getMovies(null, null));
        verify(repo, never()).findByGenreIgnoreCase(any());
        verify(repo, never()).findByLanguageIgnoreCase(any());
    }

    @Test
    void getMovies_byGenre_usesGenreQuery() {
        List<Movie> result = List.of(movie(1L, "A"));
        when(repo.findByGenreIgnoreCase("action")).thenReturn(result);

        assertSame(result, service.getMovies("action", null));
        verify(repo, never()).findAll();
    }

    @Test
    void getMovies_byLanguage_usesLanguageQuery() {
        List<Movie> result = List.of(movie(1L, "A"));
        when(repo.findByLanguageIgnoreCase("hindi")).thenReturn(result);

        assertSame(result, service.getMovies(null, "hindi"));
        verify(repo, never()).findAll();
    }

    @Test
    void getMovies_genreAndLanguage_genreTakesPriority() {
        List<Movie> result = List.of(movie(1L, "A"));
        when(repo.findByGenreIgnoreCase("action")).thenReturn(result);

        assertSame(result, service.getMovies("action", "hindi"));
        verify(repo, never()).findByLanguageIgnoreCase(any());
    }

    @Test
    void getMovies_emptyResult_returnsEmptyList() {
        when(repo.findAll()).thenReturn(List.of());

        assertTrue(service.getMovies(null, null).isEmpty());
    }

    @Test
    void getMovie_found() {
        Movie m = movie(1L, "A");
        when(repo.findById(1L)).thenReturn(Optional.of(m));

        assertSame(m, service.getMovie(1L));
    }

    @Test
    void getMovie_notFound_returns404() {
        when(repo.findById(9L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.getMovie(9L));

        assertStatus(ex, 404, "Movie not found");
    }

    @Test
    void addMovie_success_savesAndResetsClientSuppliedId() {
        Movie in = movie(777L, "Inception");
        when(repo.save(any(Movie.class))).thenAnswer(i -> i.getArgument(0));

        Movie saved = service.addMovie(in);

        assertNull(saved.getMovieId(),
                "client supplied id must be ignored so a new row is created");
        assertEquals("Inception", saved.getTitle());
        verify(repo).save(in);
    }

    @Test
    void addMovie_nullTitle_returns400() {
        Movie in = movie(null, null);

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addMovie(in));

        assertStatus(ex, 400, "title is required");
        verify(repo, never()).save(any());
    }

    @Test
    void addMovie_emptyTitle_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addMovie(movie(null, "")));

        assertEquals(400, ex.getStatusCode().value());
    }

    @Test
    void addMovie_blankTitle_returns400() {
        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.addMovie(movie(null, "    ")));

        assertEquals(400, ex.getStatusCode().value());
        verify(repo, never()).save(any());
    }

    @Test
    void updateMovie_onlyProvidedFieldsChange() {
        Movie old = movie(1L, "Old");
        when(repo.findById(1L)).thenReturn(Optional.of(old));
        when(repo.save(any(Movie.class))).thenAnswer(i -> i.getArgument(0));

        Movie patch = new Movie();
        patch.setTitle("New Title");

        Movie result = service.updateMovie(1L, patch);

        assertEquals("New Title", result.getTitle());
        assertEquals("Action", result.getGenre());
        assertEquals("English", result.getLanguage());
        assertEquals(120, result.getDuration());
        assertEquals(8.0, result.getRating());
        assertEquals("A, B", result.getCast());
        assertEquals("desc", result.getDescription());
    }

    @Test
    void updateMovie_allFieldsChange() {
        Movie old = movie(1L, "Old");
        when(repo.findById(1L)).thenReturn(Optional.of(old));
        when(repo.save(any(Movie.class))).thenAnswer(i -> i.getArgument(0));

        Movie patch = new Movie();
        patch.setTitle("T");
        patch.setGenre("Drama");
        patch.setLanguage("Hindi");
        patch.setDuration(95);
        patch.setRating(9.1);
        patch.setCast("X, Y");
        patch.setDescription("new desc");

        Movie result = service.updateMovie(1L, patch);

        assertEquals("T", result.getTitle());
        assertEquals("Drama", result.getGenre());
        assertEquals("Hindi", result.getLanguage());
        assertEquals(95, result.getDuration());
        assertEquals(9.1, result.getRating());
        assertEquals("X, Y", result.getCast());
        assertEquals("new desc", result.getDescription());
    }

    @Test
    void updateMovie_zeroDurationAndRating_areTreatedAsNotProvided() {
        Movie old = movie(1L, "Old");
        when(repo.findById(1L)).thenReturn(Optional.of(old));
        when(repo.save(any(Movie.class))).thenAnswer(i -> i.getArgument(0));

        Movie patch = new Movie();
        patch.setDuration(0);
        patch.setRating(0);

        Movie result = service.updateMovie(1L, patch);

        assertEquals(120, result.getDuration());
        assertEquals(8.0, result.getRating());
    }

    @Test
    void updateMovie_negativeDurationAndRating_areIgnored() {
        Movie old = movie(1L, "Old");
        when(repo.findById(1L)).thenReturn(Optional.of(old));
        when(repo.save(any(Movie.class))).thenAnswer(i -> i.getArgument(0));

        Movie patch = new Movie();
        patch.setDuration(-5);
        patch.setRating(-1.5);

        Movie result = service.updateMovie(1L, patch);

        assertEquals(120, result.getDuration());
        assertEquals(8.0, result.getRating());
    }

    @Test
    void updateMovie_notFound_returns404_andDoesNotSave() {
        when(repo.findById(5L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.updateMovie(5L, new Movie()));

        assertStatus(ex, 404, "Movie not found");
        verify(repo, never()).save(any());
    }

    @Test
    void deleteMovie_success_deletesAndReturnsMessage() {
        when(repo.findById(1L))
                .thenReturn(Optional.of(movie(1L, "A")));

        assertEquals("Movie deleted", service.deleteMovie(1L));
        verify(repo).deleteById(1L);
    }

    @Test
    void deleteMovie_notFound_returns404_andNeverDeletes() {
        when(repo.findById(1L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(
                ResponseStatusException.class,
                () -> service.deleteMovie(1L));

        assertStatus(ex, 404, "Movie not found");
        verify(repo, never()).deleteById(any());
    }
}