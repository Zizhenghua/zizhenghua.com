package org.example;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
@EnableCaching   // 🆕 开启缓存
public class QuantBackendApplication {
    public static void main(String[] args) {
        SpringApplication.run(QuantBackendApplication.class, args);
    }
}