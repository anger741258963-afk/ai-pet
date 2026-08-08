package com.virtualaipet.notification;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Local/test simulation only. SUCCESS here means the state machine ran, never that APNs delivered a push. */
@Component
@ConditionalOnProperty(prefix = "virtual-pet.push", name = "provider", havingValue = "LOGGING", matchIfMissing = true)
public class LoggingPushProvider implements PushProvider {
    private static final Logger log = LoggerFactory.getLogger(LoggingPushProvider.class);

    @Override
    public PushDeliveryResult send(PushDeliveryRequest request) {
        log.info("simulatedPush notification={} type={} device={} platform={} environment={} token={}",
            request.maskedNotificationId(), request.notificationType(), request.maskedDeviceTokenId(),
            request.platform(), request.environment(), request.maskedToken());
        return new PushDeliveryResult(Result.SUCCESS, "logging-simulated", null, null);
    }
}
