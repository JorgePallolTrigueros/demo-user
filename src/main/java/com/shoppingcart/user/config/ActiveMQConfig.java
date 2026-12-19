package com.shoppingcart.user.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.jms.support.converter.MappingJackson2MessageConverter;
import org.springframework.jms.support.converter.MessageType;

@Configuration(proxyBeanMethods = false)
@Profile("externo")
@EnableAsync
class ActiveMQConfig {
    @Bean
    MappingJackson2MessageConverter conversion(ObjectMapper mapper) {
        var converter = new MappingJackson2MessageConverter();
        converter.setTargetType(MessageType.TEXT);
        converter.setObjectMapper(mapper);
        converter.setTypeIdPropertyName("_type");
        return converter;
    }
}
