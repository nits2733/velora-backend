package com.velora.backend.config;

import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.time.Duration;

/** Connect/read timeouts for outbound provider calls so a stalled provider cannot pin a request thread. */
final class HttpTimeouts {

    private HttpTimeouts() {
    }

    static SimpleClientHttpRequestFactory factory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(10));
        return factory;
    }
}
