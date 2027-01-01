package com.upc.gessi.qrapids.app.domain.utils;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import javax.persistence.AttributeConverter;
import javax.persistence.Converter;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * Encrypts personal data with AES-256-GCM. Stored format: "v2:" + Base64(IV + ciphertext + tag),
 * with a new random IV for every value.
 */
@Component
@Converter
public class DataEncryptDecryptConverter implements AttributeConverter<String, String> {

    /** Tells these values apart from the old AES-CBC ones: ':' is not a Base64 character. */
    public static final String PREFIX = "v2:";

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int KEY_LENGTH_BYTES = 32;
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    // Static because Hibernate creates its own instances of the converter
    private static volatile SecretKeySpec secretKey;

    @Autowired
    public void setKey(@Value("${database.encryption.key}") String key) {
        byte[] keyBytes;
        try {
            keyBytes = Base64.getDecoder().decode(key.trim());
        } catch (IllegalArgumentException ex) {
            keyBytes = new byte[0];
        }
        if (keyBytes.length != KEY_LENGTH_BYTES) {
            throw new IllegalStateException("database.encryption.key must be 32 random bytes in Base64 (openssl rand -base64 32)");
        }
        secretKey = new SecretKeySpec(keyBytes, "AES");
    }

    @Override
    public String convertToDatabaseColumn(String attribute) {

        if (attribute == null)
            return null;

        try {
            byte[] iv = new byte[IV_LENGTH_BYTES];
            RANDOM.nextBytes(iv);

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, requireKey(), new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            byte[] encrypted = cipher.doFinal(attribute.getBytes(StandardCharsets.UTF_8));

            byte[] stored = ByteBuffer.allocate(iv.length + encrypted.length).put(iv).put(encrypted).array();
            return PREFIX + Base64.getEncoder().encodeToString(stored);
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException("Could not encrypt a database value", ex);
        }
    }

    // Fails instead of returning null, so that an unreadable value is never saved back as null
    @Override
    public String convertToEntityAttribute(String dbData) {

        if (dbData == null)
            return null;

        if (!dbData.startsWith(PREFIX))
            throw new IllegalStateException("Database value is not encrypted with AES-GCM");

        try {
            byte[] stored = Base64.getDecoder().decode(dbData.substring(PREFIX.length()));

            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, requireKey(), new GCMParameterSpec(TAG_LENGTH_BITS, stored, 0, IV_LENGTH_BYTES));
            byte[] original = cipher.doFinal(stored, IV_LENGTH_BYTES, stored.length - IV_LENGTH_BYTES);
            return new String(original, StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException ex) {
            throw new IllegalStateException("Could not decrypt a database value", ex);
        }
    }

    private static SecretKeySpec requireKey() {
        if (secretKey == null)
            throw new IllegalStateException("database.encryption.key is not configured");
        return secretKey;
    }

}
