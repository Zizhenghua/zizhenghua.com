package org.example.controller;

import io.swagger.v3.oas.annotations.Hidden;   // 🆕
import org.example.model.StockRealtime;
import org.example.repository.StockRealtimeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Hidden   // 🆕
@RestController
@Profile("!prod")
public class TestController {

    @Autowired
    private StockRealtimeRepository repository;

    @GetMapping("/test/db")
    public List<StockRealtime> testDb() {
        return repository.findAll().stream().limit(10).toList();
    }
}