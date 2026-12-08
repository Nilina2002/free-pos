package com.freepos.v1.user;

import com.freepos.v1.model.Users;

public record UserResponse(Long id, String name, Users.Role role) {
    public static UserResponse from(Users u) {
        return new UserResponse(u.getId(), u.getName(), u.getRole());
    }
}
