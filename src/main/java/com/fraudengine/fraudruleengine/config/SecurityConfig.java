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

        // this turns a validated jwt into an authenticated spring security principal with authorities
        JwtAuthenticationConverter jwtConverter = new JwtAuthenticationConverter();

        // this allows Spring Security to interpret RULE_ADMIN and RULE_VIEWER from JWTs realm_access.roles
        jwtConverter.setJwtGrantedAuthoritiesConverter(new KeycloakRoleConverter());

        http
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth


                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()


                        .requestMatchers(HttpMethod.GET, "/api/v1/rules/**")
                        // RULE_ADMIN and RULE_VIEWER can retrieve fraud rules
                        .hasAnyRole("RULE_ADMIN", "RULE_VIEWER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/rules")
                        // Only RULE_ADMIN can create fraud rules
                        .hasRole("RULE_ADMIN")
                        // Only RULE_ADMIN can update fraud rules
                        .requestMatchers(HttpMethod.PUT, "/api/v1/rules/**")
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
