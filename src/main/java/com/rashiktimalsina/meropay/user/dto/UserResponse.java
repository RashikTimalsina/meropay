package com.rashiktimalsina.meropay.user.dto;

import com.rashiktimalsina.meropay.user.entity.Role;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;

/**
 * @author RashikTimalsina
 * @created 03/06/2026
 */

@Getter
@Builder
public class UserResponse {

    private Long id;
    private String fullName;
    private String email;
    private String phoneNumber;
    private Role role;
    private boolean enabled;
    private LocalDateTime createdAt;

}