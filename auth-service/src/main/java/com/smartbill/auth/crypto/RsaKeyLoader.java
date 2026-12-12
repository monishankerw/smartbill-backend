package com.smartbill.auth.crypto;

import org.springframework.core.io.Resource;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.RSAPublicKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/** Reads RSA keys from PEM files (PKCS#8 private keys, X.509 public keys) and makes dev keys. */
public final class RsaKeyLoader {

    /** NIST and most JOSE guidance: at least 2048-bit RSA. */
    public static final int MIN_KEY_BITS = 2048;

    private RsaKeyLoader() {
    }

    public static RSAPrivateKey readPrivateKey(Resource resource) {
        byte[] der = decodePem(read(resource), "PRIVATE KEY", resource);
        try {
            RSAPrivateKey key = (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
            checkSize(key.getModulus().bitLength(), resource);
            return key;
        } catch (GeneralSecurityException | ClassCastException e) {
            throw new IllegalStateException("Not a PKCS#8 RSA private key: " + resource.getDescription(), e);
        }
    }

    public static RSAPublicKey readPublicKey(Resource resource) {
        byte[] der = decodePem(read(resource), "PUBLIC KEY", resource);
        try {
            RSAPublicKey key = (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(der));
            checkSize(key.getModulus().bitLength(), resource);
            return key;
        } catch (GeneralSecurityException | ClassCastException e) {
            throw new IllegalStateException("Not an X.509 RSA public key: " + resource.getDescription(), e);
        }
    }

    /** Derives the public key from a CRT private key, so a deployment can ship only the private PEM. */
    public static RSAPublicKey derivePublicKey(RSAPrivateKey privateKey) {
        if (!(privateKey instanceof RSAPrivateCrtKey crt)) {
            throw new IllegalStateException("Cannot derive the public key; configure public-key explicitly");
        }
        try {
            return (RSAPublicKey) KeyFactory.getInstance("RSA")
                    .generatePublic(new RSAPublicKeySpec(crt.getModulus(), crt.getPublicExponent()));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot derive RSA public key", e);
        }
    }

    public static KeyPair generate(int bits) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(bits);
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("RSA is not available", e);
        }
    }

    /** PEM text for a key, as written by {@code openssl genpkey} / {@code openssl pkey -pubout}. */
    public static String toPem(java.security.Key key) {
        String type = key instanceof java.security.PrivateKey ? "PRIVATE KEY" : "PUBLIC KEY";
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(key.getEncoded());
        return "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n";
    }

    private static String read(Resource resource) {
        if (resource == null || !resource.exists()) {
            throw new IllegalStateException("Key file not found: " + (resource == null ? "null" : resource.getDescription()));
        }
        try (InputStream in = resource.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new IllegalStateException("Cannot read key file " + resource.getDescription(), e);
        }
    }

    private static byte[] decodePem(String pem, String type, Resource resource) {
        String begin = "-----BEGIN " + type + "-----";
        String end = "-----END " + type + "-----";
        int start = pem.indexOf(begin);
        int stop = pem.indexOf(end);
        if (start < 0 || stop < start) {
            String hint = pem.contains("BEGIN RSA PRIVATE KEY")
                    ? " (PKCS#1 found; convert with: openssl pkcs8 -topk8 -nocrypt -in key.pem -out key-pkcs8.pem)" : "";
            throw new IllegalStateException("Expected a PEM '" + type + "' block in " + resource.getDescription() + hint);
        }
        String base64 = pem.substring(start + begin.length(), stop).replaceAll("\\s", "");
        return Base64.getDecoder().decode(base64);
    }

    private static void checkSize(int bits, Resource resource) {
        if (bits < MIN_KEY_BITS) {
            throw new IllegalStateException("RSA key in " + resource.getDescription() + " is " + bits
                    + " bits; at least " + MIN_KEY_BITS + " are required");
        }
    }
}
