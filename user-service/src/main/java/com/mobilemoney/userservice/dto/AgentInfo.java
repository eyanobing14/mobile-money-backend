package com.mobilemoney.userservice.dto;

import java.math.BigDecimal;

public record AgentInfo(String codeAgent, String location, BigDecimal totalCommissionEarned, String status) {}