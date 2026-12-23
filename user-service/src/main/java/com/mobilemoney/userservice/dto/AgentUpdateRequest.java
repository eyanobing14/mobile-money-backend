package com.mobilemoney.userservice.dto;

public record AgentUpdateRequest(
        String phone, String username, String email, String codeAgent, String location
) {}