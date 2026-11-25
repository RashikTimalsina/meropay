package com.rashiktimalsina.meropay.common.config;

import com.rashiktimalsina.meropay.user.entity.Role;
import com.rashiktimalsina.meropay.user.entity.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    private static final String TOKEN = "valid.jwt.token";
    private static final String EMAIL = "rashik@test.com";

    @Mock
    private JwtUtil jwtUtil;

    @Mock
    private UserDetailsService userDetailsService;

    @InjectMocks
    private JwtAuthFilter jwtAuthFilter;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("enabled user with valid token is authenticated")
    void enabledUser_withValidToken_isAuthenticated() throws Exception {
        User user = buildUser(true);
        stubValidTokenFor(user);

        jwtAuthFilter.doFilter(requestWithToken(), new MockHttpServletResponse(), new MockFilterChain());

        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    @DisplayName("disabled user with valid token is NOT authenticated")
    void disabledUser_withValidToken_isNotAuthenticated() throws Exception {
        User user = buildUser(false);
        stubValidTokenFor(user);

        jwtAuthFilter.doFilter(requestWithToken(), new MockHttpServletResponse(), new MockFilterChain());

        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    @DisplayName("token for a deleted user -> request continues without login, no crash (#8)")
    void deletedUser_withValidToken_isNotAuthenticated() throws Exception {
        when(jwtUtil.extractUsername(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL))
                .thenThrow(new UsernameNotFoundException("User not found"));
        MockFilterChain chain = new MockFilterChain();

        jwtAuthFilter.doFilter(requestWithToken(), new MockHttpServletResponse(), chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNotNull(chain.getRequest(), "filter chain must continue");
    }

    private User buildUser(boolean enabled) {
        return User.builder()
                .email(EMAIL)
                .role(Role.ROLE_USER)
                .enabled(enabled)
                .build();
    }

    private void stubValidTokenFor(User user) {
        when(jwtUtil.extractUsername(TOKEN)).thenReturn(EMAIL);
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(user);
        when(jwtUtil.isTokenValid(TOKEN, user)).thenReturn(true);
    }

    private MockHttpServletRequest requestWithToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + TOKEN);
        return request;
    }
}
