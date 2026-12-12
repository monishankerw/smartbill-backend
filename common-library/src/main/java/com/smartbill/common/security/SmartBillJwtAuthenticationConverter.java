package com.smartbill.common.security;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Maps SmartBill access-token claims to Spring Security authorities:
 * {@code roles} become {@code ROLE_<NAME>} (unknown roles are dropped), each {@code permissions}
 * entry becomes an authority of the same name (for {@code hasAuthority('invoice:create')}), and
 * OAuth2 {@code scope} values of service tokens become {@code SCOPE_<scope>}.
 */
public class SmartBillJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        for (String role : strings(jwt.getClaim(JwtClaimNames.ROLES))) {
            SmartBillRole.parse(role).ifPresent(r -> authorities.add(new SimpleGrantedAuthority(r.authority())));
        }
        for (String permission : strings(jwt.getClaim(JwtClaimNames.PERMISSIONS))) {
            authorities.add(new SimpleGrantedAuthority(permission));
        }
        for (String scope : strings(jwt.getClaim("scope"))) {
            authorities.add(new SimpleGrantedAuthority("SCOPE_" + scope));
        }
        return new JwtAuthenticationToken(jwt, authorities, jwt.getSubject());
    }

    private static Set<String> strings(Object claim) {
        Set<String> values = new LinkedHashSet<>();
        if (claim instanceof Collection<?> collection) {
            collection.stream().filter(java.util.Objects::nonNull).map(Object::toString)
                    .map(String::trim).filter(v -> !v.isEmpty()).forEach(values::add);
        } else if (claim != null) {
            for (String part : claim.toString().split("[\\s,]+")) {
                if (!part.isBlank()) {
                    values.add(part.trim());
                }
            }
        }
        return values;
    }
}
