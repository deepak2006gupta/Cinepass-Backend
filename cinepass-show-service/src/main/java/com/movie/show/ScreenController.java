package com.movie.show;


import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@CrossOrigin
public class ScreenController {

    @Autowired
    ShowService service;

    @GetMapping("/screens")
    public List<Screen> getScreens() {
        return service.getScreens();
    }

    @PostMapping("/screens")
    public Screen addScreen(@RequestBody Screen screen) {
        return service.addScreen(screen);
    }

}
