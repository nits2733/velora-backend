package com.velora.backend.dto.settings;

import java.util.List;

/**
 * What the backend sees for the calling request and which IP it would use as the rate-limit key. For checking a
 * deployment's proxy configuration (admin only): call it from a known address, with and without forged headers.
 */
public record ClientIpDiagnosticResponse(
        String resolvedClientIp,
        String peerAddress,
        boolean peerIsTrustedProxy,
        String configuredHeader,
        int configuredTrustedHops,
        String source,
        String configuredHeaderValue,
        List<String> xForwardedFor,
        String cfConnectingIp,
        String trueClientIp
) {
}
