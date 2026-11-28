package com.movie.demo;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import com.movie.movie.Movie;
import com.movie.movie.MovieController;
import com.movie.movie.MovieService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MovieControllerTest {

    @Mock
    MovieService service;

    @InjectMocks
    MovieController controller;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static Movie movie(Long id, String title) {
        Movie m = new Movie();
        m.setMovieId(id);
        m.setTitle(title);
        m.setGenre("Action");
        m.setLanguage("English");
        m.setDuration(120);
        m.setRating(8.5);
        return m;
    }

    @Test
    void getMovies_noParams_returnsList() throws Exception {
        when(service.getMovies(null, null))
                .thenReturn(List.of(
                        movie(1L, "A"),
                        movie(2L, "B")));

        mvc.perform(get("/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].title").value("A"))
                .andExpect(jsonPath("$[1].title").value("B"));
    }

    @Test
    void getMovies_withGenreAndLanguageParams_passesThemToService()
            throws Exception {
        when(service.getMovies("action", "hindi"))
                .thenReturn(List.of(movie(1L, "A")));

        mvc.perform(get("/movies")
                        .param("genre", "action")
                        .param("language", "hindi"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));

        verify(service).getMovies("action", "hindi");
    }

    @Test
    void getMovies_empty_returnsEmptyArray() throws Exception {
        when(service.getMovies(null, null)).thenReturn(List.of());

        mvc.perform(get("/movies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void getMovie_found() throws Exception {
        when(service.getMovie(1L))
                .thenReturn(movie(1L, "Inception"));

        mvc.perform(get("/movies/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movieId").value(1))
                .andExpect(jsonPath("$.title").value("Inception"))
                .andExpect(jsonPath("$.duration").value(120))
                .andExpect(jsonPath("$.rating").value(8.5));
    }

    @Test
    void getMovie_notFound_returns404() throws Exception {
        when(service.getMovie(9L))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Movie not found"));

        mvc.perform(get("/movies/9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getMovie_nonNumericId_returns400() throws Exception {
        mvc.perform(get("/movies/abc"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addMovie_returnsSavedMovie() throws Exception {
        when(service.addMovie(any(Movie.class)))
                .thenReturn(movie(10L, "Dune"));

        mvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Dune\",\"genre\":\"Sci-Fi\",\"duration\":155,\"rating\":8.0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.movieId").value(10))
                .andExpect(jsonPath("$.title").value("Dune"));
    }

    @Test
    void addMovie_missingTitle_propagates400() throws Exception {
        when(service.addMovie(any(Movie.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "title is required"));

        mvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\":\"Drama\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addMovie_malformedJson_returns400() throws Exception {
        mvc.perform(post("/movies")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{oops"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addMovie_wrongContentType_returns415() throws Exception {
        mvc.perform(post("/movies")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("title=Dune"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void updateMovie_returnsUpdatedMovie() throws Exception {
        when(service.updateMovie(eq(1L), any(Movie.class)))
                .thenReturn(movie(1L, "Renamed"));

        mvc.perform(put("/movies/1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Renamed\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Renamed"));
    }

    @Test
    void updateMovie_notFound_returns404() throws Exception {
        when(service.updateMovie(eq(9L), any(Movie.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Movie not found"));

        mvc.perform(put("/movies/9")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"X\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteMovie_returnsConfirmationText() throws Exception {
        when(service.deleteMovie(1L)).thenReturn("Movie deleted");

        mvc.perform(delete("/movies/1"))
                .andExpect(status().isOk())
                .andExpect(content().string("Movie deleted"));
    }

    @Test
    void deleteMovie_notFound_returns404() throws Exception {
        when(service.deleteMovie(9L))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Movie not found"));

        mvc.perform(delete("/movies/9"))
                .andExpect(status().isNotFound());
    }

    @Test
    void unsupportedMethod_returns405() throws Exception {
        mvc.perform(delete("/movies"))
                .andExpect(status().isMethodNotAllowed());
    }
}