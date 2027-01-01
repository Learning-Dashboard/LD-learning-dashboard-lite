package com.upc.gessi.qrapids.app.domain.utils;

import org.junit.Before;
import org.junit.Test;

import java.security.SecureRandom;
import java.util.Base64;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

public class DataEncryptDecryptConverterTest {

    private final DataEncryptDecryptConverter converter = new DataEncryptDecryptConverter();

    @Before
    public void setUp() {
        converter.setKey(randomKey(32));
    }

    @Test
    public void decryptsWhatItEncrypts() {
        String stored = converter.convertToDatabaseColumn("Núria Peña");

        assertTrue(stored.startsWith(DataEncryptDecryptConverter.PREFIX));
        assertEquals("Núria Peña", converter.convertToEntityAttribute(stored));
    }

    @Test
    public void sameValueIsStoredDifferentlyEachTime() {
        assertNotEquals(converter.convertToDatabaseColumn("test"), converter.convertToDatabaseColumn("test"));
    }

    @Test
    public void keepsNull() {
        assertNull(converter.convertToDatabaseColumn(null));
        assertNull(converter.convertToEntityAttribute(null));
    }

    @Test
    public void rejectsModifiedValues() {
        String stored = converter.convertToDatabaseColumn("test");
        byte[] bytes = Base64.getDecoder().decode(stored.substring(DataEncryptDecryptConverter.PREFIX.length()));
        bytes[bytes.length - 1] ^= 1;
        String modified = DataEncryptDecryptConverter.PREFIX + Base64.getEncoder().encodeToString(bytes);

        assertThrows(IllegalStateException.class, () -> converter.convertToEntityAttribute(modified));
    }

    @Test
    public void rejectsValuesInAnotherFormat() {
        assertThrows(IllegalStateException.class, () -> converter.convertToEntityAttribute("dGVzdA=="));
        assertThrows(IllegalStateException.class, () -> converter.convertToEntityAttribute(DataEncryptDecryptConverter.PREFIX + "dGVzdA=="));
    }

    @Test
    public void rejectsInvalidKeys() {
        assertThrows(IllegalStateException.class, () -> converter.setKey(""));
        assertThrows(IllegalStateException.class, () -> converter.setKey("not base64!"));
        assertThrows(IllegalStateException.class, () -> converter.setKey(randomKey(16)));
    }

    private static String randomKey(int length) {
        byte[] key = new byte[length];
        new SecureRandom().nextBytes(key);
        return Base64.getEncoder().encodeToString(key);
    }
}
