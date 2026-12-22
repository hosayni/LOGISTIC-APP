package com.smartlogistics.vehicle.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI vehicleServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartLogistics — Vehicle Service API")
                        .description("Gestion de la flotte de véhicules, filtres par capacité et carnet de maintenance (Membre 3 — MERYEM AIT TIMCHIRINE).")
                        .version("1.0.0")
                        .contact(new Contact().name("MERYEM AIT TIMCHIRINE")));
    }
}
