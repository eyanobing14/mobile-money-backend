package com.mobilemoney.userservice.dto;

public record PaginationInfo(
        int page,
        int size,
        long total,
        int totalPages
) {}