package com.mobilemoney.userservice.dto;

import java.util.List;

public record UserSearchResponse(
        List<UserProfileResponse> data,
        PaginationInfo pagination
) {}