package com.documentprocessor.dto;

import com.documentprocessor.entity.User.Role;

public record AuthResponse(
        String token,
        Long userId,
        String name,
        String email,
        Role role
) {}