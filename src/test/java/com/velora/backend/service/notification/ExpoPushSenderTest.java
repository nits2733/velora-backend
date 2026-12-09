package com.velora.backend.service.notification;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ExpoPushSenderTest {

    private MockRestServiceServer server;

    private ExpoPushSender sender(boolean enabled) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://exp.host/--/api/v2");
        server = MockRestServiceServer.bindTo(builder).build();
        return new ExpoPushSender(builder.build(), enabled);
    }

    @Test
    void postsOneMessagePerTokenAndReturnsNoDeadTokensOnSuccess() {
        ExpoPushSender sender = sender(true);
        server.expect(requestTo("https://exp.host/--/api/v2/push/send"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$[0].to").value("t1"))
                .andExpect(jsonPath("$[0].title").value("Hi"))
                .andExpect(jsonPath("$[0].data.bookingId").value(9))
                .andExpect(jsonPath("$[1].to").value("t2"))
                .andRespond(withSuccess("{\"data\":[{\"status\":\"ok\"},{\"status\":\"ok\"}]}", MediaType.APPLICATION_JSON));

        List<String> dead = sender.send(List.of("t1", "t2"), "Hi", "Body", Map.of("bookingId", 9));

        assertThat(dead).isEmpty();
        server.verify();
    }

    @Test
    void aDeviceNotRegisteredTicket_marksThatExactTokenDead() {
        ExpoPushSender sender = sender(true);
        server.expect(requestTo("https://exp.host/--/api/v2/push/send"))
                .andRespond(withSuccess("{\"data\":[{\"status\":\"ok\"},"
                        + "{\"status\":\"error\",\"message\":\"gone\",\"details\":{\"error\":\"DeviceNotRegistered\"}}]}",
                        MediaType.APPLICATION_JSON));

        List<String> dead = sender.send(List.of("t1", "t2"), "Hi", "Body", Map.of());

        assertThat(dead).containsExactly("t2");
    }

    @Test
    void otherTicketErrors_doNotDeleteTheToken() {
        ExpoPushSender sender = sender(true);
        server.expect(requestTo("https://exp.host/--/api/v2/push/send"))
                .andRespond(withSuccess("{\"data\":[{\"status\":\"error\",\"message\":\"rate\","
                        + "\"details\":{\"error\":\"MessageRateExceeded\"}}]}", MediaType.APPLICATION_JSON));

        assertThat(sender.send(List.of("t1"), "Hi", "Body", Map.of())).isEmpty();
    }

    @Test
    void aProviderOutage_isSwallowed() {
        ExpoPushSender sender = sender(true);
        server.expect(requestTo("https://exp.host/--/api/v2/push/send")).andRespond(withServerError());

        assertThat(sender.send(List.of("t1"), "Hi", "Body", Map.of())).isEmpty();
    }

    @Test
    void whenDisabled_nothingIsSent() {
        ExpoPushSender sender = sender(false);

        assertThat(sender.send(List.of("t1"), "Hi", "Body", Map.of())).isEmpty();

        server.verify();
    }

    @Test
    void moreThanOneHundredTokens_aresplitIntoBatches() {
        ExpoPushSender sender = sender(true);
        server.expect(requestTo("https://exp.host/--/api/v2/push/send"))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo("https://exp.host/--/api/v2/push/send"))
                .andRespond(withSuccess("{\"data\":[]}", MediaType.APPLICATION_JSON));
        List<String> tokens = java.util.stream.IntStream.range(0, 101).mapToObj(i -> "t" + i).toList();

        sender.send(tokens, "Hi", "Body", Map.of());

        server.verify();
    }
}
