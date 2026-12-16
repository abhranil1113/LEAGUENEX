package com.leaguenex;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class LeaguenexApplication {

    public static void main(String[] args) {
        SpringApplication.run(LeaguenexApplication.class, args);
    }
}
