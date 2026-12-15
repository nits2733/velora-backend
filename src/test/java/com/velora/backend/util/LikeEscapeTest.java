package com.velora.backend.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LikeEscapeTest {

    @Test
    void wildcardsAndBackslashMatchThemselves() {
        assertThat(LikeEscape.contains("50%_off\\")).isEqualTo("%50\\%\\_off\\\\%");
        assertThat(LikeEscape.contains("plain")).isEqualTo("%plain%");
    }
}
