package com.shoppingcart.user.service.user;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@Configuration(proxyBeanMethods = false)
public class JwtService {
    private final JwtEncoder encoder;
    private final Clock clock;
    private final long expiration;

    public JwtService(SecretKey key, Clock clock, @Value("${jwt.expiration}") long expiration) {
        if (expiration < 1000 || expiration > 86_400_000) throw new IllegalStateException("JWT_EXPIRATION_MS fuera de rango.");
        this.clock = clock;
        this.expiration = expiration;
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    JwtDecoder decoder(SecretKey key) {
        var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
        var dates = new JwtTimestampValidator(Duration.ZERO);
        dates.setClock(clock);
        decoder.setJwtValidator(dates);
        return decoder;
    }

    public String issue(String email, String role, String version) {
        var now = clock.instant();
        var claims = JwtClaimsSet.builder().subject(email).claim("rol", role).claim("ver", version)
                .issuedAt(now).expiresAt(now.plusMillis(expiration)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    // Al cambiar la clave cambia también la sal aleatoria de BCrypt. La huella no revela el hash de acceso.
    public static String version(String encoded) {
        try {
            byte[] fingerprint = MessageDigest.getInstance("SHA-256").digest(encoded.getBytes(StandardCharsets.UTF_8));
            return Base64.getUrlEncoder().withoutPadding().encodeToString(fingerprint);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }
}
