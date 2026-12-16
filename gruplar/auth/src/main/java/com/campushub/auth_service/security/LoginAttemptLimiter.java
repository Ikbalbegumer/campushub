package com.campushub.auth_service.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Şifre deneme saldırılarına karşı hesap (e-posta) başına deneme sınırı. Başarılı giriş sayacı sıfırlar.
 * Sayaçlar bellektedir: servis yeniden başlayınca sıfırlanır. IP'ye bakılmaz, çünkü istekler Gateway'den gelir.
 */
@Component
public class LoginAttemptLimiter {

    private static final int CLEANUP_SIZE = 10_000;

    private record Attempts(int count, Instant resetAt) {}

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final int maxAttempts;
    private final Duration window;

    public LoginAttemptLimiter(@Value("${login.max-attempts:5}") int maxAttempts,
                               @Value("${login.window-seconds:300}") long windowSeconds) {
        this.maxAttempts = maxAttempts;
        this.window = Duration.ofSeconds(windowSeconds);
    }

    /** Denemeyi sayar; sınır aşıldıysa false döner. Şifre kontrolünden önce çağrılmalı. */
    public boolean tryAcquire(String email) {
        Instant now = Instant.now();
        if (attempts.size() > CLEANUP_SIZE) {
            attempts.values().removeIf(a -> a.resetAt().isBefore(now));
        }
        Attempts current = attempts.compute(email, (key, old) ->
                old == null || old.resetAt().isBefore(now)
                        ? new Attempts(1, now.plus(window))
                        : new Attempts(old.count() + 1, old.resetAt()));
        return current.count() <= maxAttempts;
    }

    public void reset(String email) {
        attempts.remove(email);
    }
}
