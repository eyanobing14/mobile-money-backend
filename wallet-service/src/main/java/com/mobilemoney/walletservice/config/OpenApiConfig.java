// [file name]: OpenApiConfig.java
package com.mobilemoney.walletservice.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

@Configuration
public class OpenApiConfig {

    @Value("${server.port:8082}")
    private String serverPort;

    @Bean
    public OpenAPI openAPI() {
        // Serveur via Gateway
        Server gatewayServer = new Server()
                .url("http://localhost:8765/wallets")
                .description("Gateway Server (Recommandé)");

        // Serveur direct (fallback)
        Server directServer = new Server()
                .url("http://localhost:" + serverPort)
                .description("Direct Access");

        // Information de l'API
        Info info = new Info()
                .title("Wallet Service API - Mobile Money")
                .version("1.0.0")
                .description("""
                    API complète pour la gestion des portefeuilles et transactions Mobile Money.
                    
                    ## 🔐 Authentification
                    Toutes les requêtes (sauf `/fees/calculate`) nécessitent un JWT valide dans le header:
                    `Authorization: Bearer <votre_token>`
                    
                    ## 📋 Endpoints Principaux
                    - **Transactions** : Transferts, dépôts, retraits, paiements
                    - **Portefeuilles** : Consultation solde et historique
                    - **Frais** : Simulation des frais de transaction
                    - **Administration** : Gestion complète (admin uniquement)
                    
                    ## 🏗 Architecture
                    - Microservice Spring Boot 3.2.0
                    - Base de données PostgreSQL
                    - Sécurité JWT + Spring Security
                    - Service Discovery Eureka
                    """)
                .contact(new Contact()
                        .name("Support Mobile Money")
                        .email("support@mobilemoney.com"))
                .license(new License()
                        .name("Apache 2.0")
                        .url("http://www.apache.org/licenses/LICENSE-2.0.html"));

        return new OpenAPI()
                .info(info)
                .servers(List.of(gatewayServer, directServer));
    }
}