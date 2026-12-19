package com.shoppingcart.user.service.notification.impl;

import com.shoppingcart.user.dto.UserDto;
import com.shoppingcart.user.service.notification.UserNotificationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jms.JmsException;
import org.springframework.jms.core.JmsTemplate;
import org.springframework.stereotype.Service;

@Service
@Profile("externo")
public class ActiveMQUserNotificationService implements UserNotificationService {
    private final JmsTemplate jms;
    private final String recoveryQueue;
    private final String changedQueue;

    public ActiveMQUserNotificationService(JmsTemplate jms,
            @Value("${active-mq.password-recovery-queue}") String recoveryQueue,
            @Value("${active-mq.password-changed-queue}") String changedQueue) {
        this.jms = jms;
        this.recoveryQueue = recoveryQueue;
        this.changedQueue = changedQueue;
    }

    @Override public boolean sendRecoveryPasswordNotification(UserDto user) {
        return send(recoveryQueue, user);
    }

    @Override public boolean sendPasswordChangedNotification(UserDto user) {
        return send(changedQueue, user);
    }

    private boolean send(String queue, UserDto user) {
        try {
            jms.convertAndSend(queue, user);
            return true;
        } catch (JmsException ex) {
            return false;
        }
    }
}
