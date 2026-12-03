package com.documentprocessor.dto;

import com.documentprocessor.entity.User.Role;

public record UserSummaryResponse(
        Long id,
        String name,
        String email,
        Role role
) {}
