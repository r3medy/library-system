package com.library.fines;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication(scanBasePackages = "com.library")
public class FinesApplication {

    public static void main(String[] args) {
        SpringApplication.run(FinesApplication.class, args);
    }
}
