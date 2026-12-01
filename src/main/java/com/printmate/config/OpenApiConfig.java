package com.printmate.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI printMateOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("PrintMate REST API")
                        .description("Comprehensive REST API for PrintMate — Smart Online Printing & Photocopy Management System")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("PrintMate Engineering Team")
                                .email("support@printmate.com"))
                        .license(new License()
                                .name("Academic Free License")
                                .url("https://printmate.com/license")));
    }
}

