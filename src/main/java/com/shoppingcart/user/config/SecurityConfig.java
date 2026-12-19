package com.shoppingcart.user.config;

import java.time.Clock;
import io.swagger.v3.oas.annotations.security.SecurityScheme;
import io.swagger.v3.oas.annotations.enums.SecuritySchemeType;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import jakarta.servlet.DispatcherType;
import com.shoppingcart.user.filter.JwtFilter;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;

import static org.springframework.http.HttpMethod.*;
import static org.springframework.security.config.Customizer.withDefaults;
import static org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@SecurityScheme(name = "bearerAuth", type = SecuritySchemeType.HTTP, scheme = "bearer", bearerFormat = "JWT")
class SecurityConfig {
    @Bean Clock clock() { return Clock.systemUTC(); }
    @Bean PasswordEncoder encoder() { return new BCryptPasswordEncoder(12); }

    @Bean
    AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    @Profile("externo")
    SecretKey jwtKey(Environment environment) {
        for (String key : new String[]{"DB_URL", "DB_USER", "DB_PASSWORD", "ACTIVEMQ_URL", "ACTIVEMQ_USER", "ACTIVEMQ_PASSWORD"}) {
            if (environment.getRequiredProperty(key).isBlank()) throw new IllegalStateException("Falta " + key);
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(environment.getRequiredProperty("JWT_SECRET_BASE64"));
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT_SECRET_BASE64 debe usar Base64 válido.");
        }
        if (bytes.length < 32) throw new IllegalStateException("JWT_SECRET_BASE64 debe representar al menos 32 bytes.");
        return new SecretKeySpec(bytes, "HmacSHA256");
    }

    @Bean
    @Order(1)
    SecurityFilterChain api(HttpSecurity http, JwtFilter authorities) throws Exception {
        var bearer = new DefaultBearerTokenResolver();
        // La API JSON solo acepta credenciales explícitas. El formulario HTML usa una cadena independiente.
        http.securityMatcher("/v1/**")
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable())
                .cors(withDefaults())
                .requestCache(cache -> cache.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(POST, "/v1/user/login", "/v1/user/sign-up", "/v1/user/recovery-password").permitAll()
                        .requestMatchers(GET, "/v1/user", "/v1/user/").hasAnyAuthority("ADMIN", "ROLE_ADMIN")
                        .anyRequest().denyAll())
                .oauth2ResourceServer(resource -> resource
                        .bearerTokenResolver(req -> "GET".equals(req.getMethod()) ? bearer.resolve(req) : null)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(authorities)));
        return http.build();
    }

    @Bean
    SecurityFilterChain recovery(HttpSecurity http, Environment environment) throws Exception {
        http.requestCache(cache -> cache.disable())
                .headers(headers -> headers.referrerPolicy(p -> p.policy(NO_REFERRER))
                        .contentSecurityPolicy(c -> c.policyDirectives("default-src 'none'; script-src 'self'; "
                                + "style-src 'self'; img-src 'self'; connect-src 'self'; form-action 'self'; "
                                + "base-uri 'none'; frame-ancestors 'none'")))
                .authorizeHttpRequests(auth -> {
                    auth.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                            .requestMatchers(GET, "/reset-password/{uuid}", "/css/recuperar.css").permitAll()
                            .requestMatchers(POST, "/reset-password/{uuid}").permitAll();
                    if (!environment.matchesProfiles("externo")) {
                        auth.requestMatchers(GET, "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll();
                    }
                    auth.anyRequest().denyAll();
                });
        return http.build();
    }
}
