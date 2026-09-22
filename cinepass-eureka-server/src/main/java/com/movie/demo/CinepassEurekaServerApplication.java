package com.movie.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.netflix.eureka.server.EnableEurekaServer;
@EnableEurekaServer
@SpringBootApplication
public class CinepassEurekaServerApplication {

	public static void main(String[] args) {
		SpringApplication.run(CinepassEurekaServerApplication.class, args);
	}

}
