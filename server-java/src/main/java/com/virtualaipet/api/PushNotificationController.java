package com.virtualaipet.api;

import com.virtualaipet.auth.AuthInterceptor;
import com.virtualaipet.auth.CurrentUserContext;
import com.virtualaipet.notification.DevicePushTokenService;
import com.virtualaipet.notification.NotificationPreferenceService;
import com.virtualaipet.notification.PushNotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Current-user-only device and preference API. A request body never supplies userId. */
@RestController
@RequestMapping("/api/notifications")
public class PushNotificationController {
    private final DevicePushTokenService devices;
    private final NotificationPreferenceService preferences;
    private final PushNotificationService notifications;

    public PushNotificationController(DevicePushTokenService devices, NotificationPreferenceService preferences,
                                      PushNotificationService notifications) {
        this.devices = devices;
        this.preferences = preferences;
        this.notifications = notifications;
    }

    @PutMapping("/devices/current")
    public DevicePushTokenService.DeviceView register(
        @RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @Valid @RequestBody DeviceRequest request) {
        return devices.registerOrRefresh(user.userId(), new DevicePushTokenService.RegisterDeviceCommand(
            request.deviceId(), request.platform(), request.pushToken(), request.appVersion(), request.deviceModel(),
            request.environment(), request.permissionStatus(), request.timezone()));
    }

    @GetMapping("/devices/{deviceId}")
    public DevicePushTokenService.DeviceView currentDevice(
        @RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String deviceId) {
        return devices.currentDevice(user.userId(), deviceId);
    }

    @PatchMapping("/devices/{deviceId}/permission")
    public DevicePushTokenService.DeviceView permission(
        @RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable String deviceId,
        @Valid @RequestBody PermissionRequest request) {
        return devices.updatePermission(user.userId(), deviceId, request.permissionStatus());
    }

    @DeleteMapping("/devices/{deviceId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unbind(@RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
                       @PathVariable String deviceId) {
        devices.unbindCurrentDevice(user.userId(), deviceId);
    }

    @GetMapping("/preferences")
    public NotificationPreferenceService.PreferenceView preference(
        @RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user) {
        return preferences.getOrCreate(user.userId());
    }

    @PatchMapping("/preferences")
    public NotificationPreferenceService.PreferenceView updatePreference(
        @RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user,
        @Valid @RequestBody PreferenceRequest request) {
        return preferences.update(user.userId(), new NotificationPreferenceService.UpdatePreferenceCommand(
            request.enabled(), request.relationshipEnabled(), request.followUpEnabled(), request.eventEnabled(),
            request.memoryEnabled(), request.quietHoursEnabled(), request.quietStart(), request.quietEnd(),
            request.timezone(), request.dailyLimit()));
    }

    @GetMapping("/{notificationId}")
    public PushNotificationService.NotificationStatusView notification(
        @RequestAttribute(AuthInterceptor.ATTRIBUTE) CurrentUserContext user, @PathVariable long notificationId) {
        return notifications.currentUserNotification(user.userId(), notificationId);
    }

    public record DeviceRequest(
        @NotBlank @Size(max = 128) String deviceId,
        @NotBlank @Pattern(regexp = "IOS|ANDROID") String platform,
        @NotBlank @Size(max = 512) String pushToken,
        @Size(max = 64) String appVersion,
        @Size(max = 128) String deviceModel,
        @NotBlank @Pattern(regexp = "sandbox|production") String environment,
        @NotBlank @Pattern(regexp = "notDetermined|authorized|provisional|denied") String permissionStatus,
        @NotBlank @Size(max = 64) String timezone
    ) { }

    public record PermissionRequest(
        @NotBlank @Pattern(regexp = "notDetermined|authorized|provisional|denied") String permissionStatus
    ) { }

    public record PreferenceRequest(Boolean enabled, Boolean relationshipEnabled, Boolean followUpEnabled,
                                    Boolean eventEnabled, Boolean memoryEnabled, Boolean quietHoursEnabled,
                                    LocalTime quietStart, LocalTime quietEnd, @Size(max = 64) String timezone,
                                    Integer dailyLimit) { }
}
