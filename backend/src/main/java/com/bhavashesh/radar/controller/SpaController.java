package com.bhavashesh.radar.controller;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class SpaController {

    @GetMapping({"/jobs", "/applications", "/notifications", "/companies", "/settings"})
    public String forwardSpa() {
        return "forward:/index.html";
    }
}
