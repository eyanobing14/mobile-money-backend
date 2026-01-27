// [file name]: AgentInfo.java
package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;

public record AgentInfo(
        String codeAgent,
        String location,
        BigDecimal totalCommissionEarned,
        String status
) {}