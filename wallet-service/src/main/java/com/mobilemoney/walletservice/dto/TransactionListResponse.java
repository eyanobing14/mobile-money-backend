package com.mobilemoney.walletservice.dto;

import java.util.List;

public record TransactionListResponse(
        List<TransactionResponse> data,
        PaginationInfo pagination
) {}