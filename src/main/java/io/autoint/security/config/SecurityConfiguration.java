// ⚠️ REVIEW LATER: coordinate with auth module

package io.autoint.security.config;

import java.util.List;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import io.autoint.api.ApiRequestContext;
import io.autoint.api.ApiSecurityErrorHandler;
import io.autoint.config.CorsProperties;
import io.autoint.security.jwt.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfiguration {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final UserDetailsService userDetailsService;
    private final ApiSecurityErrorHandler apiSecurityErrorHandler;
    private final CorsProperties corsProperties;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(
                        req -> req
                                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ASYNC).permitAll()
                                .requestMatchers(
                                        "/api/v1/auth/**",
                                        "/swagger-ui.html",
                                        "/swagger-ui/**",
                                        "/api-docs/**",
                                        "/api/v1/attachments/**")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/auth/verify-email").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/invitations/*/validate").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/github").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/webhooks/gitlab").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/internal/pull-request-analyses/*/callback").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/internal/dependency-analyses/*/callback").permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/internal/fix-runs/*/callback").permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/v1/github/app/callback").permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/v1/auth/github/callback").permitAll()
                                .requestMatchers(HttpMethod.GET, "/api/v1/auth/google/callback").permitAll()
                                .anyRequest().authenticated())
                .sessionManagement(
                        session -> session
                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> apiSecurityErrorHandler.write(
                                request,
                                response,
                                org.springframework.http.HttpStatus.UNAUTHORIZED,
                                "UNAUTHORIZED",
                                "Authentication is required."))
                        .accessDeniedHandler((request, response, accessDeniedException) -> apiSecurityErrorHandler.write(
                                request,
                                response,
                                org.springframework.http.HttpStatus.FORBIDDEN,
                                "FORBIDDEN",
                                "You are not allowed to perform this action.")))
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .authenticationProvider(authenticationProvider());

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(corsProperties.getAllowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "Origin", ApiRequestContext.REQUEST_ID_HEADER));
        configuration.setExposedHeaders(List.of("Authorization", "Location", ApiRequestContext.REQUEST_ID_HEADER));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
