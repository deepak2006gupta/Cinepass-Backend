package com.movie;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@EnableDiscoveryClient
@EnableScheduling
@SpringBootApplication
public class CinepassShowServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(
                CinepassShowServiceApplication.class,
                args
        );
    }
}