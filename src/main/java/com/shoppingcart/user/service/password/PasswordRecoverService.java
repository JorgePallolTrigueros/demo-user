package com.shoppingcart.user.service.password;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.shoppingcart.user.dao.repository.UserRepository;
import com.shoppingcart.user.dto.UserDto;
import com.shoppingcart.user.service.notification.UserNotificationService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import static com.shoppingcart.user.util.AppUtil.validPassword;

@Service
@RequiredArgsConstructor
public class PasswordRecoverService {
    private static final Duration LIFETIME = Duration.ofMinutes(5);
    private static final Duration COOLDOWN = Duration.ofMinutes(1);
    private record Request(String email, Instant created) {}

    private final Map<String, Request> requests = new HashMap<>();
    private final UserNotificationService notifications;
    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final Clock clock;

    @Async
    public void recoverPassword(String address) {
        String email = address.strip().toLowerCase(Locale.ROOT);
        var user = users.findById(email).orElse(null);
        if (user == null) return;

        String token = UUID.randomUUID().toString();
        String key = digest(token);
        if (!reserve(email, key)) return;
        if (!notifications.sendRecoveryPasswordNotification(new UserDto(email, user.getName(), token))) {
            discard(key);
        }
    }

    private synchronized boolean reserve(String email, String key) {
        Instant now = clock.instant();
        var pending = requests.values().stream().filter(r -> r.email().equals(email)).findFirst();
        if (pending.isPresent() && now.isBefore(pending.get().created().plus(COOLDOWN))) return false;
        requests.values().removeIf(r -> r.email().equals(email));
        requests.put(key, new Request(email, now));
        return true;
    }

    @Scheduled(fixedDelay = 60_000)
    public synchronized void purge() {
        Instant now = clock.instant();
        requests.values().removeIf(r -> !now.isBefore(r.created().plus(LIFETIME)));
    }

    private synchronized void discard(String key) {
        requests.remove(key);
    }

    // Consultar y consumir comparten el mismo bloqueo. La caducidad se comprueba en cada acceso.
    private synchronized Request lookup(String token, boolean consume) {
        if (token == null || token.length() != 36) return null;
        String key = digest(token);
        Request request = requests.get(key);
        if (request == null) return null;
        if (!clock.instant().isBefore(request.created().plus(LIFETIME))) {
            requests.remove(key);
            return null;
        }
        if (consume) requests.remove(key);
        return request;
    }

    public boolean tokenIsValid(String token) {
        return lookup(token, false) != null;
    }

    public boolean changePassword(String token, String password, String confirmation) {
        if (!validPassword(password) || !password.equals(confirmation)) return false;
        Request request = lookup(token, true);
        if (request == null) return false;
        var user = users.findById(request.email()).orElse(null);
        if (user == null) return false;
        user.setPassword(encoder.encode(password));
        users.saveAndFlush(user);
        notifications.sendPasswordChangedNotification(new UserDto(user.getEmail(), user.getName(), null));
        return true;
    }

    private static String digest(String token) {
        try {
            var sha = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(sha.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
