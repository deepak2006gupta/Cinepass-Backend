package com.movie;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

import com.movie.show.Screen;
import com.movie.show.ScreenController;
import com.movie.show.ShowService;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ScreenControllerTest {

    @Mock
    ShowService service;

    @InjectMocks
    ScreenController controller;

    MockMvc mvc;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.standaloneSetup(controller).build();
    }

    private static Screen screen(Long id, String name, int capacity) {
        Screen s = new Screen();
        s.setScreenId(id);
        s.setScreenName(name);
        s.setCapacity(capacity);
        return s;
    }

    @Test
    void getScreens_returnsList() throws Exception {
        when(service.getScreens()).thenReturn(
                List.of(screen(1L, "Screen 1", 50), screen(2L, "Screen 2", 120)));

        mvc.perform(get("/screens"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].screenName").value("Screen 1"))
                .andExpect(jsonPath("$[1].capacity").value(120));
    }

    @Test
    void getScreens_empty() throws Exception {
        when(service.getScreens()).thenReturn(List.of());

        mvc.perform(get("/screens"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void addScreen_success() throws Exception {
        when(service.addScreen(any(Screen.class)))
                .thenReturn(screen(3L, "IMAX", 200));

        mvc.perform(post("/screens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"screenName\":\"IMAX\",\"capacity\":200}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.screenId").value(3))
                .andExpect(jsonPath("$.screenName").value("IMAX"));
    }

    @Test
    void addScreen_invalidCapacity_propagates400() throws Exception {
        when(service.addScreen(any(Screen.class)))
                .thenThrow(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "screenName is required and capacity must be between 1 and 260"));

        mvc.perform(post("/screens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"screenName\":\"Huge\",\"capacity\":9999}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void addScreen_malformedJson_returns400() throws Exception {
        mvc.perform(post("/screens")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("nope"))
                .andExpect(status().isBadRequest());
    }
}