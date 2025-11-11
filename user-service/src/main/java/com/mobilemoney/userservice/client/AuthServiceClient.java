package com.mobilemoney.userservice.client;

import com.mobilemoney.userservice.dto.TokenValidationRequest;
import com.mobilemoney.userservice.dto.TokenValidationResponse;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

@FeignClient(name = "auth-service", path = "/api/auth/v1")
public interface AuthServiceClient {

    @PostMapping("/validate-token")
    ResponseEntity<TokenValidationResponse> validateToken(@RequestBody TokenValidationRequest request);
}