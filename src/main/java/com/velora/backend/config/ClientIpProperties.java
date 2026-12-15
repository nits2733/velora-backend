package com.velora.backend.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

/**
 * Where the real client IP comes from. The default trusts nothing: the TCP peer address is used and every
 * forwarded header is ignored, so a forged header can never move a client into someone else's rate-limit
 * bucket. Behind a reverse proxy you operate, set exactly one of the two options below to match that proxy
 * (declaring it IS the trust decision; a private or loopback peer address is never trusted by itself), and
 * optionally pin which peer addresses that proxy connects from.
 */
@Configuration
@ConfigurationProperties(prefix = "app.client-ip")
@Getter
@Setter
public class ClientIpProperties {

    /**
     * Name of a header the edge proxy sets itself and overwrites on every request (for example
     * {@code CF-Connecting-IP}). Blank = not used.
     */
    private String header = "";

    /**
     * Number of proxies you operate/trust in front of the app that append to {@code X-Forwarded-For}. The
     * client IP is then the entry that many places from the RIGHT; anything to its left was client-supplied
     * and is ignored. 0 = not used.
     */
    private int trustedHops = 0;

    /**
     * Optional CIDR list (e.g. {@code 10.0.0.0/8}) of peer addresses the trusted proxy connects from. When set,
     * forwarded values are believed only if the TCP peer is inside one of them. Empty = the operator asserts
     * every request reaches the app through the proxy.
     */
    private java.util.List<String> trustedProxies = new java.util.ArrayList<>();

}
