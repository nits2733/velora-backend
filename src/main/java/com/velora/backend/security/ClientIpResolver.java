package com.velora.backend.security;

import com.velora.backend.config.ClientIpProperties;
import com.velora.backend.dto.settings.ClientIpDiagnosticResponse;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

/**
 * Resolves the client IP used as a rate-limit key.
 * <p>
 * The TCP peer address is the default and every forwarded header is ignored. Forwarded information is believed
 * only when the operator has explicitly declared a trusted proxy: configured which header, or how many
 * {@code X-Forwarded-For} hops, to trust (and optionally which peer addresses those proxies connect from,
 * {@code app.client-ip.trusted-proxies}), and the value is a literal IP address. A private or loopback peer is
 * NOT treated as proof of anything. The leftmost {@code X-Forwarded-For} value is never trusted - the client
 * writes it.
 * <p>
 * IPv6 clients are keyed by their /64, since a single subscriber holds a whole /64 and could otherwise
 * rotate addresses to get a fresh bucket each time.
 */
@Component
@RequiredArgsConstructor
public class ClientIpResolver {

    private static final Pattern IPV4 =
            Pattern.compile("^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$");
    private static final Pattern IPV6_CHARS = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");

    private final ClientIpProperties properties;

    public String resolve(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        String fromProxy = isTrustedProxyPeer(peer) ? forwardedClientIp(request) : null;
        String chosen = fromProxy != null ? fromProxy : peer;
        String key = canonical(chosen);
        return key != null ? key : "unknown";
    }

    /** Diagnostic view of what {@link #resolve} saw and decided; never used for any decision itself. */
    public ClientIpDiagnosticResponse describe(HttpServletRequest request) {
        String peer = request.getRemoteAddr();
        boolean internal = isTrustedProxyPeer(peer);
        String header = properties.getHeader() == null ? "" : properties.getHeader().trim();
        String headerValue = header.isEmpty() ? null : request.getHeader(header);
        String source;
        if (!internal) {
            source = "peer (forwarded headers ignored: no trusted proxy configured, or peer is not one)";
        } else if (forwardedClientIp(request) != null) {
            source = !header.isEmpty() && headerValue != null && isIpLiteral(headerValue.trim())
                    ? "header " + header : "X-Forwarded-For, " + properties.getTrustedHops() + " hop(s) from the right";
        } else {
            source = "peer (no trusted forwarded value configured or present)";
        }
        return new ClientIpDiagnosticResponse(resolve(request), peer, internal, header, properties.getTrustedHops(),
                source, headerValue, Collections.list(request.getHeaders("X-Forwarded-For")),
                request.getHeader("CF-Connecting-IP"), request.getHeader("True-Client-IP"));
    }

    private String forwardedClientIp(HttpServletRequest request) {
        String header = properties.getHeader();
        if (header != null && !header.isBlank()) {
            String value = request.getHeader(header.trim());
            if (value != null && isIpLiteral(value.trim())) {
                return value.trim();
            }
        }
        int hops = properties.getTrustedHops();
        if (hops > 0) {
            List<String> entries = new ArrayList<>();
            for (String line : Collections.list(request.getHeaders("X-Forwarded-For"))) {
                for (String part : line.split(",")) {
                    entries.add(part.trim());
                }
            }
            int index = entries.size() - hops;
            if (index >= 0 && isIpLiteral(entries.get(index))) {
                return entries.get(index);
            }
        }
        return null;
    }

    private static boolean isIpLiteral(String value) {
        if (value == null || value.isEmpty()) {
            return false;
        }
        if (IPV4.matcher(value).matches()) {
            return true;
        }
        // Must look like IPv6 (>= 2 colons) so a hostname can never reach InetAddress and trigger a DNS lookup.
        return value.chars().filter(c -> c == ':').count() >= 2 && IPV6_CHARS.matcher(value).matches();
    }

    /**
     * True only if the operator declared a trusted proxy (header or hops) and, when trusted-proxies CIDRs are
     * given, the TCP peer is inside one of them. No header/hops configured = nothing is ever trusted.
     */
    private boolean isTrustedProxyPeer(String peer) {
        boolean declared = (properties.getHeader() != null && !properties.getHeader().isBlank())
                || properties.getTrustedHops() > 0;
        if (!declared) {
            return false;
        }
        List<String> cidrs = properties.getTrustedProxies();
        if (cidrs == null || cidrs.isEmpty()) {
            return true;
        }
        if (peer == null || !isIpLiteral(peer)) {
            return false;
        }
        try {
            byte[] addr = InetAddress.getByName(peer).getAddress();
            for (String cidr : cidrs) {
                if (inCidr(addr, cidr)) {
                    return true;
                }
            }
        } catch (UnknownHostException e) {
            return false;
        }
        return false;
    }

    private static boolean inCidr(byte[] addr, String cidr) {
        try {
            String[] parts = cidr.trim().split("/");
            if (!isIpLiteral(parts[0])) {
                return false;
            }
            byte[] net = InetAddress.getByName(parts[0]).getAddress();
            if (net.length != addr.length) {
                return false;
            }
            int bits = parts.length > 1 ? Integer.parseInt(parts[1].trim()) : net.length * 8;
            if (bits < 0 || bits > net.length * 8) {
                return false;
            }
            for (int i = 0; i < bits; i++) {
                int mask = 0x80 >> (i % 8);
                if ((addr[i / 8] & mask) != (net[i / 8] & mask)) {
                    return false;
                }
            }
            return true;
        } catch (UnknownHostException | NumberFormatException e) {
            return false;
        }
    }


    private static String canonical(String ip) {
        if (ip == null || !isIpLiteral(ip)) {
            return null;
        }
        try {
            byte[] bytes = InetAddress.getByName(ip).getAddress();
            if (bytes.length == 4) {
                return InetAddress.getByAddress(bytes).getHostAddress();

            }
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 8; i++) {
                sb.append(String.format("%02x", bytes[i]));
                if (i % 2 == 1 && i < 7) {
                    sb.append(':');
                }
            }
            return sb.append("::/64").toString();
        } catch (UnknownHostException e) {
            return null;
        }
    }
}
