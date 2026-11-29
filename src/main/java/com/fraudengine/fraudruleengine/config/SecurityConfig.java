package com.fraudengine.fraudruleengine.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();

        jwtConverter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());

        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth

                        // Swagger documentation
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**")
                        .permitAll()

                        // Allow unauthenticated application health checks
                        .requestMatchers(HttpMethod.GET,
                                "/livez",
                                "/readyz",
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness")
                        .permitAll()

                        // Allow Prometheus to scrape application metrics
                        .requestMatchers(HttpMethod.GET, "/actuator/prometheus")
                        .permitAll()

                        // Restrict access to other Actuator endpoints
                        .requestMatchers("/actuator/**")
                        .denyAll()

                        // RULE_ADMIN and RULE_VIEWER can retrieve fraud rules
                        .requestMatchers(HttpMethod.GET, "/api/v1/rules/**")
                        .hasAnyRole("RULE_ADMIN", "RULE_VIEWER")

                        // Only RULE_ADMIN can create fraud rules
                        .requestMatchers(HttpMethod.POST, "/api/v1/rules")
                        .hasRole("RULE_ADMIN")

                        // Only RULE_ADMIN can update fraud rules
                        .requestMatchers(HttpMethod.PUT, "/api/v1/rules/**")
                        .hasRole("RULE_ADMIN")

                        // RULE_ADMIN and RULE_VIEWER can retrieve fraud configuration
                        .requestMatchers(HttpMethod.GET,
                                "/api/v1/fraud-configuration",
                                "/api/v1/fraud-configuration/versions")
                        .hasAnyRole("RULE_ADMIN", "RULE_VIEWER")

                        // Only RULE_ADMIN can update fraud configuration
                        .requestMatchers(HttpMethod.PUT, "/api/v1/fraud-configuration")
                        .hasRole("RULE_ADMIN")

                        // Deny other requests to fraud configuration endpoints
                        .requestMatchers(
                                "/api/v1/fraud-configuration",
                                "/api/v1/fraud-configuration/**")
                        .denyAll()


                        // Only FRAUD_ANALYST can access individual rule results
                        .requestMatchers("/api/v1/transactions/*/evaluation/rule-results")
                        .hasRole("FRAUD_ANALYST")

                        // EVALUATION_VIEWER and FRAUD_ANALYST can access overall evaluations
                        .requestMatchers("/api/v1/transactions/*/evaluation")
                        .hasAnyRole("EVALUATION_VIEWER", "FRAUD_ANALYST")

                        // Only RULE_ADMIN can initiate DLT replay
                        .requestMatchers(HttpMethod.POST, "/api/admin/dlt/reprocess")
                        .hasRole("RULE_ADMIN")

                        .anyRequest().authenticated()
                )
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt
                                .jwtAuthenticationConverter(jwtConverter)
                        )
                );

        return http.build();
    }
}