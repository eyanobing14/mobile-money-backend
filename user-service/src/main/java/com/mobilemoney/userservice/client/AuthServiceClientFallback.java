package com.mobilemoney.userservice.client;

import com.mobilemoney.userservice.dto.TokenValidationRequest;
import com.mobilemoney.userservice.dto.TokenValidationResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;

@Slf4j
@Component
public class AuthServiceClientFallback implements AuthServiceClient {

    @Override
    public ResponseEntity<TokenValidationResponse> validateToken(TokenValidationRequest request) {
        log.error("🔴 Fallback activé - Auth Service complètement indisponible");

        return ResponseEntity.ok(new TokenValidationResponse(
                false,
                null,
                null,
                null,
                null,
                null,
                "Service d'authentification temporairement indisponible (Fallback)",
                LocalDateTime.now()
        ));
    }
}