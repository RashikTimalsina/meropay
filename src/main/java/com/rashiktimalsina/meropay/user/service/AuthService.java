package com.rashiktimalsina.meropay.user.service;

import com.rashiktimalsina.meropay.common.config.JwtUtil;
import com.rashiktimalsina.meropay.common.exception.ErrorCode;
import com.rashiktimalsina.meropay.common.exception.MeroPayException;
import com.rashiktimalsina.meropay.user.dto.AuthResponse;
import com.rashiktimalsina.meropay.user.dto.LoginRequest;
import com.rashiktimalsina.meropay.user.dto.RegisterRequest;
import com.rashiktimalsina.meropay.user.entity.Role;
import com.rashiktimalsina.meropay.user.entity.User;
import com.rashiktimalsina.meropay.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final AuthenticationManager authenticationManager;

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        // BCrypt can only hash 72 bytes; Nepali letters are 3 bytes tho
        if (request.getPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new MeroPayException(ErrorCode.VALIDATION_FAILED, "Password is too long");
        }

        if (userRepository.existsByEmail(request.getEmail())) {
            throw new MeroPayException(ErrorCode.USER_ALREADY_EXISTS,
                    "Email already registered");
        }

        if (userRepository.existsByPhoneNumber(request.getPhoneNumber())) {
            throw new MeroPayException(ErrorCode.USER_ALREADY_EXISTS,
                    "Phone number already registered");
        }

        User user = User.builder()
                .fullName(request.getFullName())
                .email(request.getEmail())
                .password(passwordEncoder.encode(request.getPassword()))
                .phoneNumber(request.getPhoneNumber())
                .role(Role.ROLE_USER)
                .build();

        userRepository.save(user);
        log.info("New user registered: {}", user.getEmail());

        String token = jwtUtil.generateToken(user);

        return AuthResponse.builder()
                .token(token)
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .build();
    }

    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(
                            request.getEmail(),
                            request.getPassword()
                    )
            );
        } catch (BadCredentialsException | DisabledException e) {
            throw new MeroPayException(ErrorCode.INVALID_CREDENTIALS);
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new MeroPayException(ErrorCode.USER_NOT_FOUND));

        String token = jwtUtil.generateToken(user);
        log.info("User logged in: {}", user.getEmail());

        return AuthResponse.builder()
                .token(token)
                .email(user.getEmail())
                .fullName(user.getFullName())
                .role(user.getRole().name())
                .build();
    }
}