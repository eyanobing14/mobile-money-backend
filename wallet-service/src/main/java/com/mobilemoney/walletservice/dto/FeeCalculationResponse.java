package com.mobilemoney.walletservice.dto;

import java.math.BigDecimal;

public record FeeCalculationResponse(
        BigDecimal montantFrais,
        BigDecimal partPlateforme,
        BigDecimal partAgent,
        BigDecimal montantNet
) {}