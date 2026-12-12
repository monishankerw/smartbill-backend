package com.smartbill.gateway;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import reactor.core.publisher.Mono;
import reactor.netty.DisposableServer;
import reactor.netty.http.server.HttpServer;
import reactor.netty.http.server.HttpServerRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Fake downstream services and a fake JWKS endpoint for gateway tests. */
final class TestBackends {

    static final String ISSUER = "https://auth.test.smartbill";
    static final String KEY_ID = "test-signing-key";
    static final RSAKey SIGNING_KEY = generateKey();
    static final RSAKey FOREIGN_KEY = generateKey();

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private TestBackends() {
    }

    private static RSAKey generateKey() {
        try {
            return new RSAKeyGenerator(2048).keyID(KEY_ID).generate();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Starts a fake service that echoes what it received, serves the JWKS, and has a slow endpoint. */
    static DisposableServer start(String serviceName) {
        String jwks = new JWKSet(SIGNING_KEY.toPublicJWK()).toString();
        return HttpServer.create()
                .host("127.0.0.1")
                .port(0)
                .route(routes -> routes
                        .get("/oauth2/jwks", (req, res) -> res.header("Content-Type", "application/json")
                                .sendString(Mono.just(jwks)))
                        .route(req -> req.uri().contains("/slow"), (req, res) -> Mono.delay(Duration.ofSeconds(3))
                                .then(res.sendString(Mono.just("too late")).then()))
                        .route(req -> true, (req, res) -> req.receive().aggregate().asString().defaultIfEmpty("")
                                .flatMap(body -> res.header("Content-Type", "application/json")
                                        .sendString(Mono.just(echo(serviceName, req, body))).then())))
                .bindNow();
    }

    private static String echo(String serviceName, HttpServerRequest request, String body) {
        Map<String, Object> echo = new LinkedHashMap<>();
        echo.put("service", serviceName);
        echo.put("method", request.method().name());
        echo.put("path", request.fullPath());
        echo.put("correlationId", request.requestHeaders().get("X-Correlation-Id"));
        echo.put("tenantHeader", request.requestHeaders().get("X-Tenant-Id"));
        echo.put("userHeader", request.requestHeaders().get("X-User-Id"));
        echo.put("shopHeader", request.requestHeaders().get("X-Shop-Id"));
        echo.put("hasAuthorization", request.requestHeaders().contains("Authorization"));
        echo.put("bodyLength", body.length());
        try {
            return MAPPER.writeValueAsString(echo);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    static String token(String subject) {
        return token(subject, ISSUER, Instant.now().plusSeconds(600), SIGNING_KEY);
    }

    static String token(String subject, String issuer, Instant expiresAt, RSAKey key) {
        try {
            JWTClaimsSet claims = new JWTClaimsSet.Builder()
                    .subject(subject)
                    .issuer(issuer)
                    .issueTime(Date.from(Instant.now().minusSeconds(5)))
                    .expirationTime(Date.from(expiresAt))
                    .claim("tenant_id", "tenant-a")
                    .claim("roles", List.of("SHOP_OWNER"))
                    .claim("shop_ids", List.of("shop-1"))
                    .build();
            SignedJWT jwt = new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY_ID).build(), claims);
            jwt.sign(new RSASSASigner(key));
            return jwt.serialize();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }
}
