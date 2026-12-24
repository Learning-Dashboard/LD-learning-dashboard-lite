package com.upc.gessi.qrapids.app.domain.utils;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Cipher;
import javax.crypto.spec.IvParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

@RunWith(SpringRunner.class)
@DataJpaTest(properties = {
        // Same table names as in the application: AppConfig does not use the Spring Boot naming strategies
        "spring.jpa.hibernate.naming.implicit-strategy=org.hibernate.boot.model.naming.ImplicitNamingStrategyJpaCompliantImpl",
        "spring.jpa.hibernate.naming.physical-strategy=org.hibernate.boot.model.naming.PhysicalNamingStrategyStandardImpl"
})
@Transactional(propagation = Propagation.NOT_SUPPORTED) // so that the migration commits or rolls back by itself
public class StudentDataEncryptionMigrationTest {

    private static final String OLD_KEY = "aaaaaaaaaaaaaaaa";
    private static final String OLD_IV = "bbbbbbbbbbbbbbbb";

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private PlatformTransactionManager transactionManager;

    private final DataEncryptDecryptConverter converter = new DataEncryptDecryptConverter();

    @Before
    public void setUp() throws Exception {
        converter.setKey(Base64.getEncoder().encodeToString(new byte[32]));
        jdbcTemplate.update("INSERT INTO student (id, name) VALUES (1, ?)", encryptLegacy("Núria"));
        jdbcTemplate.update("INSERT INTO student (id, name) VALUES (2, NULL)");
        jdbcTemplate.update("INSERT INTO studentidentity (id, username, studentId) VALUES (1, ?, 1)", encryptLegacy("nuria"));
    }

    @After
    public void tearDown() {
        jdbcTemplate.update("DELETE FROM studentidentity");
        jdbcTemplate.update("DELETE FROM student");
    }

    @Test
    public void reEncryptsOldValuesOnlyOnce() {
        migration(OLD_KEY, OLD_IV).run(null);

        String name = storedName();
        assertEquals("Núria", converter.convertToEntityAttribute(name));
        assertEquals("nuria", converter.convertToEntityAttribute(storedUsername()));

        migration("", "").run(null);
        assertEquals(name, storedName());
    }

    @Test
    public void failsWithoutTheOldKey() {
        String name = storedName();

        assertThrows(IllegalStateException.class, () -> migration("", "").run(null));
        assertEquals(name, storedName());
    }

    @Test
    public void changesNothingIfAnyValueCannotBeDecrypted() {
        String name = storedName();
        jdbcTemplate.update("UPDATE studentidentity SET username = 'dGVzdA=='");

        assertThrows(IllegalStateException.class, () -> migration(OLD_KEY, OLD_IV).run(null));
        assertEquals(name, storedName());
    }

    private StudentDataEncryptionMigration migration(String key, String initVector) {
        return new StudentDataEncryptionMigration(jdbcTemplate, transactionManager, converter, key, initVector);
    }

    private String storedName() {
        return jdbcTemplate.queryForObject("SELECT name FROM student WHERE id = 1", String.class);
    }

    private String storedUsername() {
        return jdbcTemplate.queryForObject("SELECT username FROM studentidentity WHERE id = 1", String.class);
    }

    private static String encryptLegacy(String value) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/CBC/PKCS5Padding");
        cipher.init(Cipher.ENCRYPT_MODE,
                new SecretKeySpec(OLD_KEY.getBytes(StandardCharsets.UTF_8), "AES"),
                new IvParameterSpec(OLD_IV.getBytes(StandardCharsets.UTF_8)));
        return Base64.getEncoder().encodeToString(cipher.doFinal(value.getBytes(StandardCharsets.UTF_8)));
    }
}
