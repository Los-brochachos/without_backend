package com.without.without_backend;

import java.util.TimeZone;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
public class WithoutBackendApplication {

	public static void main(String[] args) {
		// Hora de Perú en cualquier servidor (Render usa UTC): LocalDate/LocalDateTime.now() y los registros dependen de esto.
		TimeZone.setDefault(TimeZone.getTimeZone("America/Lima"));
		SpringApplication.run(WithoutBackendApplication.class, args);
	}

}
