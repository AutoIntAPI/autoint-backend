package io.autoint;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class AutointApplication {

	public static void main(String[] args) {
		SpringApplication.run(AutointApplication.class, args);
	}

}
