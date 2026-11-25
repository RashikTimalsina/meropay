package com.rashiktimalsina.meropay.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * @author RashikTimalsina
 * @created 30/05/2026
 */

@Getter
@Setter
public class RegisterRequest {

    @NotBlank(message = "Full name is required")
    private String fullName;

    @NotBlank(message = "Email is required")
    @Email(message = "Invalid email format")
    private String email;

    @NotBlank(message = "Password is required")
    @Size(min = 8, max = 72, message = "Password must be 8 to 72 characters long")
    private String password;

    @NotBlank(message = "Phone number is required")
    @Pattern(regexp = "^9[78]\\d{8}$", message = "Invalid phone number format]")
    private String phoneNumber;

}
