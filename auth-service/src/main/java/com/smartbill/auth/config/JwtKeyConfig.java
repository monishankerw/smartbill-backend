package com.smartbill.auth.config;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.jwk.JWK;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import com.smartbill.auth.crypto.RsaKeyLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.authorization.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration;
import org.springframework.util.StringUtils;

import java.security.KeyPair;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * RSA keys for signing and publishing tokens.
 * <ul>
 *   <li>{@link #jwkSource} holds every public key plus the active private key; Spring Authorization
 *       Server serves its public part at {@code /oauth2/jwks}.</li>
 *   <li>{@link #jwtEncoder} sees only the active key, so tokens are always signed with it.</li>
 *   <li>{@link #jwtDecoder} verifies tokens presented to this service with the same keys, plus
 *       issuer, expiry and audience checks.</li>
 * </ul>
 * Rotation: generate a new key, make it the signing key and move the old public key to
 * {@code previous-public-keys} until the longest-lived token signed with it has expired.
 */
@Configuration(proxyBeanMethods = false)
public class JwtKeyConfig {

    private static final Logger log = LoggerFactory.getLogger(JwtKeyConfig.class);

    @Bean
    SigningKeys signingKeys(AuthProperties properties) {
        AuthProperties.Jwt jwt = properties.getJwt();
        AuthProperties.KeyLocation signing = jwt.getSigningKey();
        RSAKey active;
        if (signing.getPrivateKey() != null) {
            if (!StringUtils.hasText(signing.getId())) {
                throw new IllegalStateException("smartbill.auth.jwt.signing-key.id (AUTH_JWT_KEY_ID) is required");
            }
            RSAPrivateKey privateKey = RsaKeyLoader.readPrivateKey(signing.getPrivateKey());
            RSAPublicKey publicKey = signing.getPublicKey() != null
                    ? RsaKeyLoader.readPublicKey(signing.getPublicKey())
                    : RsaKeyLoader.derivePublicKey(privateKey);
            active = rsaKey(publicKey, signing.getId()).privateKey(privateKey).build();
        } else if (jwt.isGenerateDevKey()) {
            KeyPair pair = RsaKeyLoader.generate(2048);
            String kid = "dev-" + java.util.UUID.randomUUID();
            log.warn("No JWT signing key configured: generated ephemeral development key {}. "
                    + "Tokens become invalid on restart. Never use this in production.", kid);
            active = rsaKey((RSAPublicKey) pair.getPublic(), kid).privateKey((RSAPrivateKey) pair.getPrivate()).build();
        } else {
            throw new IllegalStateException("No JWT signing key: set AUTH_JWT_PRIVATE_KEY_LOCATION and AUTH_JWT_KEY_ID "
                    + "(or AUTH_JWT_GENERATE_DEV_KEY=true for local development)");
        }
        List<JWK> published = new ArrayList<>();
        published.add(active);
        for (AuthProperties.KeyLocation previous : jwt.getPreviousPublicKeys()) {
            if (!StringUtils.hasText(previous.getId()) || previous.getPublicKey() == null) {
                throw new IllegalStateException("Each previous-public-keys entry needs id and public-key");
            }
            published.add(rsaKey(RsaKeyLoader.readPublicKey(previous.getPublicKey()), previous.getId()).build());
        }
        return new SigningKeys(active, new JWKSet(published));
    }

    private static RSAKey.Builder rsaKey(RSAPublicKey publicKey, String kid) {
        return new RSAKey.Builder(publicKey).keyID(kid).keyUse(KeyUse.SIGNATURE).algorithm(JWSAlgorithm.RS256);
    }

    @Bean
    JWKSource<SecurityContext> jwkSource(SigningKeys keys) {
        return new ImmutableJWKSet<>(keys.all());
    }

    @Bean
    JwtEncoder jwtEncoder(SigningKeys keys) {
        return new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(keys.active())));
    }

    @Bean
    JwtDecoder jwtDecoder(JWKSource<SecurityContext> jwkSource, AuthProperties properties) {
        NimbusJwtDecoder decoder = (NimbusJwtDecoder) OAuth2AuthorizationServerConfiguration.jwtDecoder(jwkSource);
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<Collection<String>>("aud",
                aud -> aud != null && aud.contains(properties.getAudience()));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                JwtValidators.createDefaultWithIssuer(properties.getIssuer()), audience));
        return decoder;
    }

    /** The active signing key (with private part) and the published set. */
    public record SigningKeys(RSAKey active, JWKSet all) {
        public String activeKeyId() {
            return active.getKeyID();
        }
    }
}
