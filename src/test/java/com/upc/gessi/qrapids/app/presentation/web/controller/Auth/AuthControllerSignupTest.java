package com.upc.gessi.qrapids.app.presentation.web.controller.Auth;

import com.upc.gessi.qrapids.app.domain.models.AppUser;
import com.upc.gessi.qrapids.app.domain.models.Question;
import com.upc.gessi.qrapids.app.domain.models.UserGroup;
import com.upc.gessi.qrapids.app.domain.repositories.AppUser.UserRepository;
import com.upc.gessi.qrapids.app.domain.repositories.Question.QuestionRepository;
import com.upc.gessi.qrapids.app.domain.repositories.UserGroup.UserGroupRepository;
import org.junit.Before;
import org.junit.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Collections;
import java.util.Optional;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;

public class AuthControllerSignupTest {

    private final UserRepository userRepository = mock(UserRepository.class);
    private final UserGroupRepository userGroupRepository = mock(UserGroupRepository.class);
    private final QuestionRepository questionRepository = mock(QuestionRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final Question question = new Question("question");

    private MockMvc mockMvc;

    @Before
    public void setUp() {
        AuthController controller = new AuthController(encoder);
        ReflectionTestUtils.setField(controller, "userRepository", userRepository);
        ReflectionTestUtils.setField(controller, "userGroupRepository", userGroupRepository);
        ReflectionTestUtils.setField(controller, "questionRepository", questionRepository);
        mockMvc = MockMvcBuilders.standaloneSetup(controller).build();

        when(userRepository.count()).thenReturn(2L);
        when(userRepository.findByUsername("admin")).thenReturn(new AppUser("admin", "admin@test", true, "hash"));
        when(userRepository.findByUsername("student")).thenReturn(new AppUser("student", "student@test", false, "hash"));
        when(questionRepository.findById(3L)).thenReturn(Optional.of(question));
    }

    @Test
    public void rejectsPublicSignup() throws Exception {
        mockMvc.perform(signup()).andExpect(redirectedUrl("/login?error=User+does+not+have+permission"));

        verify(userRepository, never()).save(any());
    }

    @Test
    public void rejectsSignupFromUsersThatAreNotAdministrators() throws Exception {
        mockMvc.perform(signup().principal(session("student")))
                .andExpect(redirectedUrl("/login?error=User+does+not+have+permission"));

        verify(userRepository, never()).save(any());
    }

    @Test
    public void createsTheFirstUserWithoutTheIdAndAdminParameters() throws Exception {
        when(userRepository.count()).thenReturn(0L);

        mockMvc.perform(signup().param("id", "1").param("admin", "true"))
                .andExpect(redirectedUrl("/login?success=Success"));

        AppUser user = savedUser();
        assertNull(user.getId());
        assertFalse(user.getAdmin());
        assertEquals("new", user.getUsername());
        assertEquals("new@test", user.getEmail());
        assertSame(question, user.getAppuser_question());
        assertTrue(encoder.matches("answer", user.getQuestion()));
        assertTrue(encoder.matches("password", user.getPassword()));
    }

    @Test
    public void administratorsCreateUsersAndAdministratorsButNeverOverwriteThem() throws Exception {
        mockMvc.perform(signup().principal(session("admin")).param("id", "1").param("admin", "true"))
                .andExpect(redirectedUrl("/login?success=Success"));

        AppUser user = savedUser();
        assertNull(user.getId());
        assertTrue(user.getAdmin());
    }

    @Test
    public void usersCreatedByAdministratorsAreNotAdministratorsByDefault() throws Exception {
        mockMvc.perform(signup().principal(session("admin")));

        assertFalse(savedUser().getAdmin());
    }

    @Test
    public void newUsersJoinTheDefaultGroup() throws Exception {
        UserGroup group = new UserGroup();
        when(userGroupRepository.count()).thenReturn(1L);
        when(userGroupRepository.existsByDefaultGroupIsTrue()).thenReturn(true);
        when(userGroupRepository.findByDefaultGroupIsTrue()).thenReturn(group);

        mockMvc.perform(signup().principal(session("admin")).param("admin", "true"));

        AppUser user = savedUser();
        assertFalse(user.getAdmin());
        assertSame(group, user.getUserGroup());
    }

    private static MockHttpServletRequestBuilder signup() {
        return post("/signup")
                .param("username", "new")
                .param("email", "new@test")
                .param("password", "password")
                .param("appuser_question", "3")
                .param("question", "answer");
    }

    private static UsernamePasswordAuthenticationToken session(String username) {
        return new UsernamePasswordAuthenticationToken(username, null, Collections.emptyList());
    }

    private AppUser savedUser() {
        ArgumentCaptor<AppUser> user = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(user.capture());
        return user.getValue();
    }
}
