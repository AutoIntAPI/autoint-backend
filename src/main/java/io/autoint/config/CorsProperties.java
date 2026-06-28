package io.autoint.config;

import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import lombok.Getter;
import lombok.Setter;

@Configuration
@ConfigurationProperties(prefix = "autoint.cors")
@Getter
@Setter
public class CorsProperties {

	private List<String> allowedOrigins = List.of(
			"http://localhost:5173",
			"http://127.0.0.1:5173",
			"https://autoint.dev",
			"https://www.autoint.dev");
}
