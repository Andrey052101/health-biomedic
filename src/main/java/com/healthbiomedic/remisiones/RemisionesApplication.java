package com.healthbiomedic.remisiones;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling  // copias de seguridad diarias
public class RemisionesApplication {

	public static void main(String[] args) {
		SpringApplication.run(RemisionesApplication.class, args);
	}

}
