package com.fraudengine.fraudruleengine.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {
        String schemeName = "bearerAuth";

        return new OpenAPI()
                .components(new Components()
                        .addSecuritySchemes(schemeName,
                                new SecurityScheme()
                                        // tells Swagger that the API expects a Bearer token
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        // documents the token format
                                        .bearerFormat("JWT")))
                .addSecurityItem(
                        // applies the authentication scheme to the documented operations by default
                        new SecurityRequirement().addList(schemeName)
                );
    }
}
