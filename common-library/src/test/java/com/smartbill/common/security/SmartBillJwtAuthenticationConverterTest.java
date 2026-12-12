package com.smartbill.common.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SmartBillJwtAuthenticationConverterTest {

    @Test
    void mapsRolesPermissionsAndScopes() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "RS256").subject("user-1")
                .claim("roles", List.of("CASHIER", "BOGUS"))
                .claim("permissions", List.of("invoice:create"))
                .claim("scope", "internal.read internal.write")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();

        var authentication = new SmartBillJwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getName()).isEqualTo("user-1");
        assertThat(authentication.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_CASHIER", "invoice:create", "SCOPE_internal.read",
                        "SCOPE_internal.write");
    }
}
