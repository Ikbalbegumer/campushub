package com.campushub.auth_service.service;
import com.campushub.auth_service.dto.LoginRequest;
import com.campushub.auth_service.dto.LoginResponse;
import com.campushub.auth_service.dto.RegisterRequest;
import com.campushub.auth_service.dto.RegisterResponse;
import com.campushub.auth_service.exception.ApiException;
import com.campushub.auth_service.model.Role;
import com.campushub.auth_service.model.User;
import com.campushub.auth_service.repository.UserRepository;
import com.campushub.auth_service.security.JwtService;
import com.campushub.auth_service.security.LoginAttemptLimiter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptLimiter loginLimiter;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService,
                       LoginAttemptLimiter loginLimiter) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginLimiter = loginLimiter;
    }

    public RegisterResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.getEmail())) {
            throw new ApiException(HttpStatus.CONFLICT, "USER_ALREADY_EXISTS", "Email is already registered.");
        }

        User user = new User(
                request.getName(),
                request.getEmail(),
                passwordEncoder.encode(request.getPassword()),
                Role.STUDENT // rol istekten alınmaz: yoksa herkes kendini SYSTEM_ADMIN yapabilir
        );

        User savedUser;
        try {
            savedUser = userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // Aynı e-posta ile aynı anda gelen iki istekten ikincisi
            throw new ApiException(HttpStatus.CONFLICT, "USER_ALREADY_EXISTS", "Email is already registered.");
        }
        return new RegisterResponse(savedUser.getId(), savedUser.getName(), savedUser.getEmail());
    }

    public LoginResponse login(LoginRequest request) {
        if (!loginLimiter.tryAcquire(request.getEmail())) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many login attempts. Please try again later.");
        }

        User user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password."));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "Invalid email or password.");
        }

        loginLimiter.reset(request.getEmail());
        String token = jwtService.generateToken(user);
        return new LoginResponse(token, user.getId());
    }

    public Map<String, Object> getUserById(Long id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User " + id + " does not exist."));

        return Map.of(
                "id", user.getId(),
                "name", user.getName(),
                "email", user.getEmail(),
                "role", user.getRole().name()
        );
    }
}