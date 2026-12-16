package com.smartlogistics.shipment.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI shipmentServiceOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("SmartLogistics - Shipment Service API")
                        .description("API de gestion des expéditions, colis et notifications asynchrones RabbitMQ")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("TMIMI SAAD")
                                .email("saad.tmimi@smartlogistics.com")));
    }
}
