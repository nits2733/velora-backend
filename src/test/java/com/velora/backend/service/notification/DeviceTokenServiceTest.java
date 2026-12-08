package com.velora.backend.service.notification;

import com.velora.backend.dto.notification.RegisterDeviceRequest;
import com.velora.backend.entity.notification.DevicePlatform;
import com.velora.backend.entity.notification.DeviceToken;
import com.velora.backend.entity.user.User;
import com.velora.backend.exception.ResourceNotFoundException;
import com.velora.backend.repository.notification.DeviceTokenRepository;
import com.velora.backend.repository.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceTokenServiceTest {

    @Mock private DeviceTokenRepository deviceTokenRepository;
    @Mock private UserRepository userRepository;
    @InjectMocks private DeviceTokenService service;

    private final RegisterDeviceRequest request = new RegisterDeviceRequest("ExponentPushToken[abc]", DevicePlatform.ANDROID);

    @Test
    void register_createsARowForANewToken() {
        User user = new User();
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(deviceTokenRepository.findByToken("ExponentPushToken[abc]")).thenReturn(Optional.empty());

        service.register(7L, request);

        ArgumentCaptor<DeviceToken> saved = ArgumentCaptor.forClass(DeviceToken.class);
        verify(deviceTokenRepository).save(saved.capture());
        assertThat(saved.getValue().getUser()).isSameAs(user);
        assertThat(saved.getValue().getToken()).isEqualTo("ExponentPushToken[abc]");
        assertThat(saved.getValue().getPlatform()).isEqualTo(DevicePlatform.ANDROID);
        assertThat(saved.getValue().getCreatedAt()).isNotNull();
    }

    @Test
    void register_movesAnExistingTokenToTheNewUser() {
        User newOwner = new User();
        Instant old = Instant.parse("2026-01-01T00:00:00Z");
        DeviceToken existing = DeviceToken.builder().token("ExponentPushToken[abc]").user(new User())
                .platform(DevicePlatform.IOS).createdAt(old).lastSeenAt(old).build();
        when(userRepository.findById(9L)).thenReturn(Optional.of(newOwner));
        when(deviceTokenRepository.findByToken("ExponentPushToken[abc]")).thenReturn(Optional.of(existing));

        service.register(9L, request);

        assertThat(existing.getUser()).isSameAs(newOwner);
        assertThat(existing.getPlatform()).isEqualTo(DevicePlatform.ANDROID);
        assertThat(existing.getCreatedAt()).isEqualTo(old);
        assertThat(existing.getLastSeenAt()).isAfter(old);
        verify(deviceTokenRepository).save(existing);
    }

    @Test
    void register_rejectsAnUnknownUser() {
        when(userRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.register(1L, request)).isInstanceOf(ResourceNotFoundException.class);
        verify(deviceTokenRepository, never()).save(any());
    }

    @Test
    void unregister_onlyDeletesTheCallersOwnToken() {
        service.unregister(7L, "ExponentPushToken[abc]");

        verify(deviceTokenRepository).deleteByTokenAndUserId("ExponentPushToken[abc]", 7L);
    }
}
