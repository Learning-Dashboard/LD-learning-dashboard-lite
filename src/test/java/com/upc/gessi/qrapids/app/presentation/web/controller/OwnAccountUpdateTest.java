package com.upc.gessi.qrapids.app.presentation.web.controller;

import com.upc.gessi.qrapids.app.domain.models.AppUser;
import com.upc.gessi.qrapids.app.domain.repositories.AppUser.UserRepository;
import org.junit.Before;
import org.junit.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

/** /setupUser and /profile/update change the user of the session, whatever id the form contains. */
public class OwnAccountUpdateTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AppUser user = new AppUser("user", "user@test", false, "old");
    private final AppUser admin = new AppUser("admin", "admin@test", true, "old");

    private MockMvc mockMvc;

    @Before
    public void setUp() {
        HomeController home = new HomeController(encoder);
        UserProfileController profile = new UserProfileController(encoder);
        ReflectionTestUtils.setField(home, "userRepository", userRepository);
        ReflectionTestUtils.setField(profile, "userRepository", userRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(home, profile).build();

        when(userRepository.findByUsername("user")).thenReturn(user);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
    }

    @Test
    public void setupUserChangesOnlyTheUserOfTheSession() throws Exception {
        update("/setupUser", "/home?success=User+is+ready");
    }

    @Test
    public void profileUpdateChangesOnlyTheUserOfTheSession() throws Exception {
        update("/profile/update", "/profile?success=Data+updated");
    }

    private void update(String path, String redirect) throws Exception {
        mockMvc.perform(post(path)
                .principal(new UsernamePasswordAuthenticationToken("user", null, Collections.emptyList()))
                .param("id", "1")
                .param("admin", "true")
                .param("email", "new@test")
                .param("question", "answer")
                .param("password", "new"))
                .andExpect(redirectedUrl(redirect));

        verify(userRepository).save(user);
        verify(userRepository, never()).save(admin);
        assertEquals("new@test", user.getEmail());
        assertTrue(encoder.matches("new", user.getPassword()));
        assertFalse(user.getAdmin());
        assertEquals("old", admin.getPassword());
    }
}
