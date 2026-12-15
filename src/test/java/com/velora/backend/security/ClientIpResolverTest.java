package com.velora.backend.security;

import com.velora.backend.config.ClientIpProperties;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;

class ClientIpResolverTest {

    private static ClientIpResolver resolver(String header, int hops, String... cidrs) {
        ClientIpProperties props = new ClientIpProperties();
        props.setHeader(header);
        props.setTrustedHops(hops);
        props.setTrustedProxies(java.util.List.of(cidrs));
        return new ClientIpResolver(props);
    }

    private static MockHttpServletRequest request(String peer) {
        MockHttpServletRequest r = new MockHttpServletRequest();
        r.setRemoteAddr(peer);
        return r;
    }

    @Test
    void byDefaultNoForwardedHeaderIsTrustedAndThePeerIsUsed() {
        MockHttpServletRequest r = request("10.0.0.9");
        r.addHeader("X-Forwarded-For", "1.2.3.4");
        r.addHeader("CF-Connecting-IP", "5.6.7.8");

        assertThat(resolver("", 0).resolve(r)).isEqualTo("10.0.0.9");
    }

    @Test
    void aPrivateOrLoopbackPeerIsNeverEnoughToTrustAForwardedHeader() {
        for (String peer : new String[]{"10.0.0.9", "127.0.0.1", "192.168.1.5", "172.16.0.2", "169.254.8.8", "::1", "fd00::5"}) {
            MockHttpServletRequest r = request(peer);
            r.addHeader("X-Forwarded-For", "1.2.3.4");
            r.addHeader("CF-Connecting-IP", "5.6.7.8");
            ClientIpResolver none = resolver("", 0);
            assertThat(none.resolve(r)).isNotIn("1.2.3.4", "5.6.7.8");
        }
    }

    @Test
    void whenTrustedProxyCidrsAreSetOnlyPeersInsideThemAreBelieved() {
        MockHttpServletRequest viaProxy = request("10.0.0.9");
        viaProxy.addHeader("CF-Connecting-IP", "198.51.100.4");
        MockHttpServletRequest attacker = request("203.0.113.50");
        attacker.addHeader("CF-Connecting-IP", "198.51.100.4");
        MockHttpServletRequest otherPrivate = request("192.168.0.7");
        otherPrivate.addHeader("CF-Connecting-IP", "198.51.100.4");

        ClientIpResolver r = resolver("CF-Connecting-IP", 0, "10.0.0.0/8", "2001:db8::/32");
        assertThat(r.resolve(viaProxy)).isEqualTo("198.51.100.4");
        assertThat(r.resolve(attacker)).isEqualTo("203.0.113.50");
        assertThat(r.resolve(otherPrivate)).isEqualTo("192.168.0.7");
    }

    @Test
    void malformedCidrsNeverMatchAndFailClosedToThePeer() {
        MockHttpServletRequest r = request("10.0.0.9");
        r.addHeader("CF-Connecting-IP", "198.51.100.4");

        assertThat(resolver("CF-Connecting-IP", 0, "garbage", "10.0.0.0/99", "10.0.0.0/x").resolve(r)).isEqualTo("10.0.0.9");
    }

    @Test
    void forgedHeadersCannotChangeTheKeyWhenNothingIsConfigured() {
        MockHttpServletRequest a = request("203.0.113.50");
        a.addHeader("X-Forwarded-For", "1.1.1.1");
        MockHttpServletRequest b = request("203.0.113.50");
        b.addHeader("X-Forwarded-For", "2.2.2.2");

        assertThat(resolver("", 0).resolve(a)).isEqualTo(resolver("", 0).resolve(b)).isEqualTo("203.0.113.50");
    }


    @Test
    void theLeftmostXForwardedForEntryIsNeverTrustedOnlyTheOneAddedByTheTrustedProxy() {
        MockHttpServletRequest r = request("10.0.0.9");
        r.addHeader("X-Forwarded-For", "6.6.6.6, 198.51.100.4"); // 6.6.6.6 is whatever the client wrote
        r.addHeader("X-Forwarded-For", "10.9.9.9");               // appended by an inner proxy

        assertThat(resolver("", 2).resolve(r)).isEqualTo("198.51.100.4");
        assertThat(resolver("", 1).resolve(r)).isEqualTo("10.9.9.9");
    }

    @Test
    void tooFewEntriesOrGarbageFallBackToThePeerInsteadOfTrustingAnything() {
        MockHttpServletRequest r = request("10.0.0.9");
        r.addHeader("X-Forwarded-For", "not-an-ip");

        assertThat(resolver("", 1).resolve(r)).isEqualTo("10.0.0.9");
        assertThat(resolver("", 3).resolve(r)).isEqualTo("10.0.0.9");
    }

    @Test
    void aHostnameInAHeaderIsRejectedAndNeverResolved() {
        MockHttpServletRequest r = request("10.0.0.9");
        r.addHeader("CF-Connecting-IP", "cafe.beef");

        assertThat(resolver("CF-Connecting-IP", 0).resolve(r)).isEqualTo("10.0.0.9");
    }

    @Test
    void ipv6ClientsAreKeyedByTheirSlash64SoRotatingAddressesDoesNotGiveFreshBuckets() {
        MockHttpServletRequest a = request("10.0.0.9");
        a.addHeader("CF-Connecting-IP", "2001:db8:1:2:aaaa:bbbb:cccc:dddd");
        MockHttpServletRequest b = request("10.0.0.9");
        b.addHeader("CF-Connecting-IP", "2001:db8:1:2:1:2:3:4");
        MockHttpServletRequest other = request("10.0.0.9");
        other.addHeader("CF-Connecting-IP", "2001:db8:1:3::1");

        ClientIpResolver r = resolver("CF-Connecting-IP", 0);
        assertThat(r.resolve(a)).isEqualTo(r.resolve(b));
        assertThat(r.resolve(a)).isNotEqualTo(r.resolve(other));
    }

    @Test
    void distinctIpv4ClientsGetDistinctKeys() {
        MockHttpServletRequest a = request("10.0.0.9");
        a.addHeader("CF-Connecting-IP", "198.51.100.1");
        MockHttpServletRequest b = request("10.0.0.9");
        b.addHeader("CF-Connecting-IP", "198.51.100.2");

        ClientIpResolver r = resolver("CF-Connecting-IP", 0);
        assertThat(r.resolve(a)).isEqualTo("198.51.100.1");
        assertThat(r.resolve(b)).isEqualTo("198.51.100.2");
    }
}
