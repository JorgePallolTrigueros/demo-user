package com.shoppingcart.user.config;

import java.util.Base64;
import java.util.UUID;
import jakarta.jms.Session;
import org.apache.activemq.command.ActiveMQTextMessage;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.shoppingcart.user.dto.UserDto;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ExternalConfigTests {
    @Test
    void requiresAnExplicitKeyWithAtLeast32Bytes() {
        var config = new SecurityConfig();
        var env = new MockEnvironment();
        assertThrows(IllegalStateException.class, () -> config.jwtKey(env));
        for (String variable : new String[]{"DB_URL", "DB_USER", "DB_PASSWORD", "ACTIVEMQ_URL", "ACTIVEMQ_USER", "ACTIVEMQ_PASSWORD"}) {
            env.setProperty(variable, UUID.randomUUID().toString());
        }
        assertThrows(IllegalStateException.class, () -> config.jwtKey(env));
        env.setProperty("JWT_SECRET_BASE64", Base64.getEncoder().encodeToString(new byte[31]));
        assertThrows(IllegalStateException.class, () -> config.jwtKey(env));
        env.setProperty("JWT_SECRET_BASE64", Base64.getEncoder().encodeToString(new byte[32]));
        assertEquals(32, config.jwtKey(env).getEncoded().length);
    }

    @Test
    void jmsContractUsesJsonWithoutShippingTheCustomerAddressOrPhone() throws Exception {
        var mapper = new ObjectMapper();
        var converter = new ActiveMQConfig().conversion(mapper);
        Session local = mock(Session.class);
        when(local.createTextMessage()).thenAnswer(invocation -> new ActiveMQTextMessage());
        when(local.createTextMessage(anyString())).thenAnswer(invocation -> {
            var message = new ActiveMQTextMessage();
            message.setText(invocation.getArgument(0));
            return message;
        });
        String token = UUID.randomUUID().toString();
        var request = new UserDto("prueba@example.invalid", "Luz", token);
        var message = (ActiveMQTextMessage) converter.toMessage(request, local);
        assertEquals(UserDto.class.getName(), message.getStringProperty("_type"));
        var json = mapper.readTree(message.getText());
        assertEquals(3, json.size());
        assertTrue(token.equals(json.get("token").asText()));
        var changed = new UserDto(request.email(), request.name(), null);
        var confirmation = (ActiveMQTextMessage) converter.toMessage(changed, local);
        var result = mapper.readTree(confirmation.getText());
        assertEquals(2, result.size());
        assertTrue(result.has("email") && result.has("name"));
    }
}
