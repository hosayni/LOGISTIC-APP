package com.smartlogistics.driver.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI driverServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartLogistics — Driver & Assignment Service API")
                        .description("Gestion des chauffeurs, affectations véhicule/chauffeur/expédition et appels résilients OpenFeign + Resilience4j (Membre 4 — HALA EL HMAIDI).")
                        .version("1.0.0")
                        .contact(new Contact().name("HALA EL HMAIDI")));
    }
}
