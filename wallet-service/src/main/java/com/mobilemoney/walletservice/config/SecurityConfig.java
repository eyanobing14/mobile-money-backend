// [file name]: SecurityConfig.java - DÉSACTIVÉ
// package com.mobilemoney.walletservice.config;

// import lombok.RequiredArgsConstructor;
// import org.springframework.context.annotation.Bean;
// import org.springframework.context.annotation.Configuration;
// import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
// import org.springframework.security.config.annotation.web.builders.HttpSecurity;
// import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
// import org.springframework.security.config.http.SessionCreationPolicy;
// import org.springframework.security.web.SecurityFilterChain;
// import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

// @Configuration
// @EnableWebSecurity
// @EnableMethodSecurity(prePostEnabled = true)
// @RequiredArgsConstructor
// public class SecurityConfig {

//     private final JwtAuthenticationFilter jwtAuthenticationFilter;
//     private final RateLimitFilter rateLimitFilter;

//     @Bean
//     public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
//         http
//                 .csrf(csrf -> csrf.disable())
//                 .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
//                 .authorizeHttpRequests(auth -> auth
//                         // 🔥 CORRECTION : Autoriser l'endpoint /api/v1/fees/calculate
//                         .requestMatchers("/api/v1/fees/calculate").permitAll()

//                         // Endpoints publics
//                         .requestMatchers(
//                                 "/actuator/health",
//                                 "/actuator/info",
//                                 "/health",
//                                 "/info",
//                                 // Swagger
//                                 "/v3/api-docs/**",
//                                 "/swagger-ui/**",
//                                 "/swagger-ui.html",
//                                 "/webjars/**",
//                                 "/swagger-resources/**",
//                                 "/configuration/**",
//                                 // Admin endpoints temporairement publics
//                                 "/api/v1/admin/**"
//                         ).permitAll()

//                         .requestMatchers("/actuator/**").hasRole("ADMIN")

//                         // 🔥 CORRECTION : Les vrais chemins sans préfixe /wallets
//                         .requestMatchers("/api/v1/wallets/me/**").authenticated()
//                         .requestMatchers("/api/v1/transactions/**").authenticated()
//                         // .requestMatchers("/api/v1/admin/**").permitAll() // Déjà dans permitAll() ci-dessus

//                         .anyRequest().authenticated()
//                 )
//                 .addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class)
//                 .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

//         return http.build();
//     }
// }