package com.kitchentable.web;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class BootstrapRoutesController {

    @GetMapping("/recipes")
    public String recipesPlaceholder() {
        return "recipes/list";
    }

    @GetMapping("/admin")
    public String adminPlaceholder() {
        return "admin/dashboard";
    }
}
