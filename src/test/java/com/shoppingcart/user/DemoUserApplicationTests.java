package com.shoppingcart.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.shoppingcart.user.dao.repository.UserRepository;
import com.shoppingcart.user.dto.UserDto;
import com.shoppingcart.user.service.notification.UserNotificationService;
import com.shoppingcart.user.service.password.PasswordRecoverService;
import java.time.*;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import javax.sql.DataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.MockMvcPrint;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "cors.origin=https://cliente.example")
@ActiveProfiles("demo")
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class DemoUserApplicationTests {
    private static final String API = "/v1/user";
    private static final String RESET = "/reset-password/";
    private final String email = UUID.randomUUID() + "@example.invalid";
    private final String password = UUID.randomUUID().toString();

    @Autowired MockMvc web;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @Autowired PasswordRecoverService recovery;
    @Autowired Messages messages;
    @Autowired TestClock clock;

    static class Messages implements UserNotificationService {
        UserDto last;
        boolean delivered;
        AtomicInteger changed = new AtomicInteger();

        @Override public boolean sendRecoveryPasswordNotification(UserDto user) {
            last = user;
            return delivered;
        }
        @Override public boolean sendPasswordChangedNotification(UserDto user) {
            assertNull(user.token());
            changed.incrementAndGet();
            return true;
        }
    }

    static class TestClock extends Clock {
        Instant now;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(now, zone); }
        @Override public Instant instant() { return now; }
    }

    @TestConfiguration
    static class LocalOnly {
        @Bean @Primary Messages messages() { return new Messages(); }
        @Bean @Primary TestClock testClock() { return new TestClock(); }
    }

    @BeforeEach
    void reset() {
        messages.last = null;
        messages.changed.set(0);
        messages.delivered = true;
        clock.now = Instant.now();
    }

    @Test
    void localProfileIsIsolated(@Autowired DataSource source, @Autowired ApplicationContext context) throws Exception {
        try (var connection = source.getConnection()) {
            assertTrue(connection.getMetaData().getURL().startsWith("jdbc:h2:mem:"));
        }
        assertTrue(context.getBeansOfType(JmsTemplate.class).isEmpty());
        web.perform(options(API + "/login").header("Origin", "https://cliente.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk()).andExpect(header().string("Access-Control-Allow-Origin", "https://cliente.example"));
        web.perform(options(API + "/login").header("Origin", "https://otro.example")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isForbidden());
    }

    @Test
    void duplicateSignUpCannotOverwriteAnExistingAccount() throws Exception {
        String jwt = register();
        var user = users.findById(email).orElseThrow();
        assertEquals("GUEST", user.getRol());
        assertTrue(encoder.matches(password, user.getPassword()));
        signUp(UUID.randomUUID().toString()).andExpect(status().isConflict());
        login(password).andExpect(status().isOk());
        login(UUID.randomUUID().toString()).andExpect(status().isUnauthorized());
        web.perform(get(API + "/")).andExpect(status().isUnauthorized());
        web.perform(get(API + "/").header("Authorization", "Bearer " + jwt)).andExpect(status().isForbidden());
        web.perform(get(API).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
    }

    @Test
    void adminListChecksCurrentRoleAndExpiry() throws Exception {
        register();
        String jwt = adminToken();
        for (String path : new String[]{API, API + "/"}) {
            web.perform(get(path).header("Authorization", "Bearer " + jwt))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$[0].email").exists()).andExpect(jsonPath("$[0].name").exists())
                    .andExpect(jsonPath("$[*].password").isEmpty()).andExpect(jsonPath("$[*].address").isEmpty());
        }
        var user = users.findById(email).orElseThrow();
        user.setRol("GUEST");
        users.saveAndFlush(user);
        web.perform(get(API).header("Authorization", "Bearer " + jwt)).andExpect(status().isUnauthorized());
        String current = adminToken();
        clock.now = clock.now.plusSeconds(3601);
        web.perform(get(API).header("Authorization", "Bearer " + current)).andExpect(status().isUnauthorized());
    }

    @Test
    void malformedRequestsAndPrivilegeFieldsAreRejected() throws Exception {
        signUp("x").andExpect(status().isBadRequest());
        web.perform(post(API + "/login").contentType(APPLICATION_JSON)).andExpect(status().isBadRequest());
        web.perform(post(API + "/recovery-password").contentType(APPLICATION_JSON)
                        .content("{\"email\":\"invalido\"}")).andExpect(status().isBadRequest());
        var data = mapper.valueToTree(registration(password));
        ((com.fasterxml.jackson.databind.node.ObjectNode) data).put("rol", "ADMIN");
        web.perform(post(API + "/sign-up").contentType(APPLICATION_JSON).content(data.toString()))
                .andExpect(status().isBadRequest());
        assertFalse(users.existsById(email));
    }

    @Test
    void resetRequiresCsrfAndChangesThePasswordOnlyOnce() throws Exception {
        requestReset();
        assertNull(messages.last);
        register();
        String previous = adminToken();
        String url = RESET + requestReset();
        web.perform(get(url)).andExpect(status().isOk()).andExpect(view().name("reset-password"))
                .andExpect(content().string(containsString("name=\"_csrf\"")))
                .andExpect(header().string("Referrer-Policy", "no-referrer"))
                .andExpect(header().string("Cache-Control", containsString("no-store")));
        String next = UUID.randomUUID().toString();
        web.perform(post(url).param("password", next).param("confirmPassword", next)).andExpect(status().isForbidden());
        web.perform(post(url).with(csrf()).param("password", next).param("confirmPassword", password))
                .andExpect(status().isBadRequest());
        web.perform(post(url).with(csrf()).param("password", next).param("confirmPassword", next))
                .andExpect(status().isOk()).andExpect(view().name("password-changed"));
        assertEquals(1, messages.changed.get());
        web.perform(post(url).with(csrf()).param("password", next).param("confirmPassword", next))
                .andExpect(status().isGone());
        web.perform(get(API).header("Authorization", "Bearer " + previous)).andExpect(status().isUnauthorized());
        login(password).andExpect(status().isUnauthorized());
        login(next).andExpect(status().isOk());
    }

    @Test
    void cooldownExpiryReplacementAndFailedNotifications() throws Exception {
        register();
        String first = requestReset();
        assertTrue(first.equals(requestReset()));
        clock.now = clock.now.plusSeconds(60);
        String second = requestReset();
        web.perform(get(RESET + first)).andExpect(status().isGone());
        assertTrue(recovery.tokenIsValid(second));
        clock.now = clock.now.plusSeconds(300);
        web.perform(get(RESET + second)).andExpect(status().isGone());
        messages.delivered = false;
        String failed = requestReset();
        assertFalse(recovery.tokenIsValid(failed));
    }

    @Test
    void concurrentResetConsumesTheTokenOnce() throws Exception {
        register();
        String token = requestReset();
        String next = UUID.randomUUID().toString();
        var first = CompletableFuture.supplyAsync(() -> recovery.changePassword(token, next, next));
        var second = CompletableFuture.supplyAsync(() -> recovery.changePassword(token, next, next));
        assertNotEquals(first.join(), second.join());
        assertEquals(1, messages.changed.get());
    }

    private Map<String, String> registration(String key) {
        return Map.of("name", "Luz", "address", "Calle de prueba", "phoneNumber", "000",
                "email", email, "user", email, "password", key);
    }

    private ResultActions signUp(String key) throws Exception {
        return web.perform(post(API + "/sign-up").contentType(APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(registration(key))));
    }

    private String register() throws Exception { return token(signUp(password)); }

    private String adminToken() throws Exception {
        var user = users.findById(email).orElseThrow();
        user.setRol("ADMIN");
        users.saveAndFlush(user);
        return token(login(password));
    }

    private String token(ResultActions result) throws Exception {
        return mapper.readTree(result.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray())
                .get("jwt").asText();
    }

    private ResultActions login(String key) throws Exception {
        return web.perform(post(API + "/login").contentType(APPLICATION_JSON)
                .content(mapper.writeValueAsBytes(Map.of("user", email, "password", key))));
    }

    private String requestReset() throws Exception {
        web.perform(post(API + "/recovery-password").contentType(APPLICATION_JSON)
                        .content(mapper.writeValueAsBytes(Map.of("email", email))))
                .andExpect(status().isOk()).andExpect(content().string(""));
        return messages.last == null ? null : messages.last.token();
    }
}
