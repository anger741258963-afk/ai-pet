package com.virtualaipet.notification;

public interface PushProvider {
    PushDeliveryResult send(PushDeliveryRequest request);

    record PushDeliveryRequest(long notificationId, String notificationType, long deviceTokenId,
                               String pushToken, String platform, String environment,
                               String title, String body, String deepLink) {
        public String maskedToken() {
            if (pushToken == null || pushToken.length() < 8) return "***";
            return "***" + pushToken.substring(pushToken.length() - 6);
        }

        public String maskedNotificationId() {
            String value = Long.toString(notificationId);
            return value.length() <= 3 ? "***" : "***" + value.substring(value.length() - 3);
        }

        public String maskedDeviceTokenId() {
            String value = Long.toString(deviceTokenId);
            return value.length() <= 2 ? "***" : "***" + value.substring(value.length() - 2);
        }
    }

    record PushDeliveryResult(Result result, String providerMessageId, String errorCode, String errorMessage) {
        public PushDeliveryResult {
            if (result == null) throw new IllegalArgumentException("push result is required");
        }
    }

    enum Result { SUCCESS, RETRYABLE_FAILURE, FINAL_FAILURE, INVALID_TOKEN }
}
