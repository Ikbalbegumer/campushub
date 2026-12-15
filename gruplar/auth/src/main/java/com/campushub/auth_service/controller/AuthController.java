package com.campushub.auth_service.controller;

import com.campushub.auth_service.dto.LoginRequest;
import com.campushub.auth_service.dto.RegisterRequest;
import com.campushub.auth_service.exception.ApiException;
import com.campushub.auth_service.service.AuthService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@SuppressWarnings("rawtypes")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/auth/register")
    public ResponseEntity register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(request));
    }

    @PostMapping("/auth/login")
    public ResponseEntity login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authService.login(request));
    }

    /** Token geçerliyse sahibini döner; geçersizse 401. */
    @GetMapping("/auth/validate")
    public ResponseEntity<Map<String, Object>> validate(Authentication auth) {
        if (auth == null) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "Invalid or expired token.");
        }
        Map<String, Object> user = authService.getUserById((Long) auth.getPrincipal());
        return ResponseEntity.ok(Map.of(
                "valid", true, "userId", user.get("id"), "email", user.get("email"), "role", user.get("role")));
    }

    @GetMapping("/users/{id}")
    public ResponseEntity getUserById(@PathVariable Long id, Authentication auth) {
        boolean admin = auth.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SYSTEM_ADMIN"));
        if (!admin && !id.equals(auth.getPrincipal())) {
            throw new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "You can only view your own user.");
        }
        return ResponseEntity.ok(authService.getUserById(id));
    }
}