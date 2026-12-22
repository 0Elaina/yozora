package com.nep.yozora.common.core.properties;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class InternalAuthPropertiesTest {

    @Test
    void matchesTrimsConfiguredAndCandidateTokensAndFailsClosedWhenBlank() {
        InternalAuthProperties configured = new InternalAuthProperties("  secret-internal-token  ");
        assertThat(configured.isConfigured()).isTrue();
        assertThat(configured.matches("secret-internal-token")).isTrue();
        assertThat(configured.matches(" secret-internal-token ")).isTrue();
        assertThat(configured.matches("wrong-token")).isFalse();
        assertThat(configured.matches(null)).isFalse();
        assertThat(configured.matches("   ")).isFalse();

        InternalAuthProperties unconfigured = new InternalAuthProperties("   ");
        assertThat(unconfigured.isConfigured()).isFalse();
        assertThat(unconfigured.matches("secret-internal-token")).isFalse();
        assertThat(unconfigured.matches("")).isFalse();
    }
}
