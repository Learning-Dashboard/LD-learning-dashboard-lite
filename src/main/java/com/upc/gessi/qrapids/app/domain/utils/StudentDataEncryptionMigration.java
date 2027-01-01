package com.upc.gessi.qrapids.app.domain.utils;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/**
 * One-time re-encryption of the student data stored with the old AES-CBC key and static IV.
 * It runs at startup, before the application serves requests, and does nothing once every value
 * is in the new format. All the values are converted in one transaction, or none is.
 */
@Component
public class StudentDataEncryptionMigration implements ApplicationRunner {

    private static final Logger logger = LoggerFactory.getLogger(StudentDataEncryptionMigration.class);

    private final JdbcTemplate jdbcTemplate;
    private final TransactionTemplate transactionTemplate;
    private final DataEncryptDecryptConverter converter;
    private final String legacyKey;
    private final String legacyInitVector;

    public StudentDataEncryptionMigration(JdbcTemplate jdbcTemplate,
                                          PlatformTransactionManager transactionManager,
                                          DataEncryptDecryptConverter converter,
                                          @Value("${database.encryption.legacy.key:}") String legacyKey,
                                          @Value("${database.encryption.legacy.initvector:}") String legacyInitVector) {
        this.jdbcTemplate = jdbcTemplate;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
        this.converter = converter;
        this.legacyKey = legacyKey;
        this.legacyInitVector = legacyInitVector;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer migrated = transactionTemplate.execute(status ->
                migrateColumn("student", "name") + migrateColumn("studentidentity", "username"));

        if (migrated != null && migrated > 0) {
            logger.info("Re-encrypted {} student values. Remove DATABASE_ENCRYPTION_LEGACY_KEY and "
                    + "DATABASE_ENCRYPTION_LEGACY_INITVECTOR from the environment.", migrated);
        }
    }

    // Table and column are constants of this class, never external input
    private int migrateColumn(String table, String column) {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, " + column + " AS stored FROM " + table
                        + " WHERE " + column + " IS NOT NULL AND " + column + " NOT LIKE ?",
                DataEncryptDecryptConverter.PREFIX + "%");

        if (!rows.isEmpty() && (legacyKey.isEmpty() || legacyInitVector.isEmpty())) {
            throw new IllegalStateException("There are student values encrypted with the old key. Set "
                    + "DATABASE_ENCRYPTION_LEGACY_KEY and DATABASE_ENCRYPTION_LEGACY_INITVECTOR to migrate them.");
        }

        for (Map<String, Object> row : rows) {
            String value;
            try {
                value = decryptLegacy((String) row.get("stored"));
            } catch (GeneralSecurityException | CharacterCodingException | IllegalArgumentException ex) {
                throw new IllegalStateException("Could not decrypt " + table + "." + column + " with id "
                        + row.get("id") + " using the old key. No value has been changed.", ex);
            }
            jdbcTemplate.update("UPDATE " + table + " SET " + column + " = ? WHERE id = ?",
                    converter.convertToDatabaseColumn(value), row.get("id"));
        }
        return rows.size();
    }

    private String decryptLegacy(String stored) throws GeneralSecurityException, CharacterCodingException {
        // CBC is only used to read the values stored by older versions; new values are written with AES-GCM.
        // It runs at startup on data from our own database, so nobody can use it as a padding oracle.
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding"); // nosemgrep: java.lang.security.audit.cbc-padding-oracle.cbc-padding-oracle
        cipher.init(Cipher.DECRYPT_MODE,
                new SecretKeySpec(legacyKey.getBytes(StandardCharsets.UTF_8), "AES"),
                new IvParameterSpec(legacyInitVector.getBytes(StandardCharsets.UTF_8)));
        byte[] original = cipher.doFinal(Base64.getDecoder().decode(stored));
        // Strict decoding: a wrong key can get past the CBC padding check and produce garbage
        return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(original)).toString();
    }

}
