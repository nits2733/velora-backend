package com.velora.backend.service.booking;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class CityResolverTest {

    @Test
    void recognisesACityAnywhereInTheAddressAndItsOldNames() {
        assertThat(CityResolver.resolve(null, "12 MG Road, Indiranagar, Bangalore 560038")).isEqualTo("Bengaluru");
        assertThat(CityResolver.resolve(null, "Andheri West, MUMBAI")).isEqualTo("Mumbai");
        assertThat(CityResolver.resolve(null, "Sector 62, Noida")).isEqualTo("Delhi NCR");
        assertThat(CityResolver.resolve(null, "Koramangala, Bengaluru")).isEqualTo("Bengaluru");
    }

    @Test
    void aMoreSpecificNameWinsOverItsParentCity() {
        assertThat(CityResolver.resolve(null, "Vashi, Navi Mumbai")).isEqualTo("Mumbai");
        assertThat(CityResolver.resolve(null, "Connaught Place, New Delhi")).isEqualTo("Delhi NCR");
    }

    @Test
    void anExplicitCityBeatsTheAddressAndAnUnknownOneIsKeptAsTyped() {
        assertThat(CityResolver.resolve("pune", "Somewhere in Mumbai")).isEqualTo("Pune");
        assertThat(CityResolver.resolve("  Shimla ", "Mall Road")).isEqualTo("Shimla");
    }

    @Test
    void anUnrecognisedOrMissingAddressGivesNoCity() {
        assertThat(CityResolver.resolve(null, "Plot 4, Main Street")).isNull();
        assertThat(CityResolver.resolve(null, null)).isNull();
        assertThat(CityResolver.resolve("", null)).isNull();
    }
}
