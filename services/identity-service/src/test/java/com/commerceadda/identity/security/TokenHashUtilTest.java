package com.commerceadda.identity.security;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class TokenHashUtilTest {

    @Test
    void generatesOpaqueTokensAndDeterministicSha256Hex() {
        String token1 = TokenHashUtil.generateOpaqueToken();
        String token2 = TokenHashUtil.generateOpaqueToken();

        assertThat(token1).isNotBlank().isNotEqualTo(token2);

        String hash1 = TokenHashUtil.sha256Hex(token1);
        String hash1Again = TokenHashUtil.sha256Hex(token1);
        assertThat(hash1).hasSize(64).isEqualTo(hash1Again).isNotEqualTo(token1);
    }
}
