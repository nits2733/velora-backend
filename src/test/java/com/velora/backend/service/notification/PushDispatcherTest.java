package com.velora.backend.service.notification;

import com.velora.backend.entity.notification.DeviceToken;
import com.velora.backend.repository.notification.DeviceTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PushDispatcherTest {

    @Mock private DeviceTokenRepository deviceTokenRepository;
    @Mock private PushSender pushSender;
    @InjectMocks private PushDispatcher dispatcher;

    private DeviceToken token(String value) {
        return DeviceToken.builder().token(value).build();
    }

    @Test
    void sendsToEveryDeviceOfTheUserCarryingTheBookingId() {
        when(deviceTokenRepository.findByUserId(5L)).thenReturn(List.of(token("t1"), token("t2")));
        when(pushSender.send(anyList(), anyString(), anyString(), anyMap())).thenReturn(List.of());

        dispatcher.dispatch(5L, "Assigned", "You have a new job", 99L);

        verify(pushSender).send(List.of("t1", "t2"), "Assigned", "You have a new job", Map.of("bookingId", 99L));
    }

    @Test
    void aUserWithNoDevices_sendsNothing() {
        when(deviceTokenRepository.findByUserId(5L)).thenReturn(List.of());

        dispatcher.dispatch(5L, "t", "b", null);

        verifyNoInteractions(pushSender);
    }

    @Test
    void tokensTheProviderReportsDead_areRemoved() {
        when(deviceTokenRepository.findByUserId(5L)).thenReturn(List.of(token("t1"), token("t2")));
        when(pushSender.send(anyList(), anyString(), anyString(), anyMap())).thenReturn(List.of("t2"));

        dispatcher.dispatch(5L, "t", "b", null);

        verify(deviceTokenRepository).deleteByTokenIn(List.of("t2"));
    }

    @Test
    void noDeadTokens_meansNoDelete() {
        when(deviceTokenRepository.findByUserId(5L)).thenReturn(List.of(token("t1")));
        when(pushSender.send(anyList(), anyString(), anyString(), anyMap())).thenReturn(List.of());

        dispatcher.dispatch(5L, "t", "b", null);

        verify(deviceTokenRepository, never()).deleteByTokenIn(any());
    }

    @Test
    void aFailingProvider_neverPropagatesToTheCaller() {
        when(deviceTokenRepository.findByUserId(eq(5L))).thenReturn(List.of(token("t1")));
        when(pushSender.send(anyList(), anyString(), anyString(), anyMap())).thenThrow(new RuntimeException("boom"));

        dispatcher.dispatch(5L, "t", "b", null);
    }
}
