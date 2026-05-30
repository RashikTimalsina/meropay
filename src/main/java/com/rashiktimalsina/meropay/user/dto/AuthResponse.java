package com.rashiktimalsina.meropay.user.dto;

import lombok.Getter;
import lombok.Setter;

/**
 * @author RashikTimalsina
 * @created 30/05/2026
 */

@Getter
@Setter
public class AuthResponse {

    private String token;
    private String email;
    private String fullName;
    private String role;


}
