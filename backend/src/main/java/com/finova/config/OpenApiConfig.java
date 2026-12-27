package com.finova.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {
    @Bean
    public OpenAPI finovaOpenApi() {
        return new OpenAPI().info(new Info()
                .title("FINOVA API")
                .description("Smart Finance. Smarter Decisions.")
                .version("0.1.0"));
    }
}
