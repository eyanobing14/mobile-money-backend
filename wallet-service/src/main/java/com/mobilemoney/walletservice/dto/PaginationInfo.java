package com.mobilemoney.walletservice.dto;

public record PaginationInfo(
        int page,
        int size,
        long total,
        int totalPages
) {}