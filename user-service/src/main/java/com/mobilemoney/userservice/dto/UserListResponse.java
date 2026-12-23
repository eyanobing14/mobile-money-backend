package com.mobilemoney.userservice.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.domain.Page;

import java.util.List;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class UserListResponse {
    private List<UserProfileResponse> content;
    private int currentPage;
    private long totalItems;
    private int totalPages;
    private int size;

    public static UserListResponse fromPage(Page<UserProfileResponse> page) {
        return new UserListResponse(
            page.getContent(),
            page.getNumber(),
            page.getTotalElements(),
            page.getTotalPages(),
            page.getSize()
        );
    }
}
