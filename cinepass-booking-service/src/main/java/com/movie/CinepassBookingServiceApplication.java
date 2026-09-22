package com.movie;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
@EnableDiscoveryClient
@SpringBootApplication
public class CinepassBookingServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(CinepassBookingServiceApplication.class, args);
	}

}
