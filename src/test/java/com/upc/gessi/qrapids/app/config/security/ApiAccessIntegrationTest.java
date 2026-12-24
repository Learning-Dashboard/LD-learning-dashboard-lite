package com.upc.gessi.qrapids.app.config.security;

import com.upc.gessi.qrapids.app.config.libs.AuthTools;
import com.upc.gessi.qrapids.app.domain.controllers.UsersController;
import com.upc.gessi.qrapids.app.domain.models.AppUser;
import com.upc.gessi.qrapids.app.domain.repositories.AppUser.UserRepository;
import com.upc.gessi.qrapids.app.domain.repositories.Route.RouteRepository;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.http.HttpMessageConvertersAutoConfiguration;
import org.springframework.boot.autoconfigure.security.servlet.SecurityFilterAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.DispatcherServletAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.error.ErrorMvcAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.COOKIE_STRING;
import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.LD_API_KEY_HEADER;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.mockito.Mockito.when;

/** Runs the real security configuration on Tomcat, because the path decoding is done by the container. */
@RunWith(SpringRunner.class)
@SpringBootTest(classes = ApiAccessIntegrationTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "security.enable=true",
                "security.api.enable=true",
                "security.jwt.secret=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "ld.api.key=" + ApiAccessIntegrationTest.API_KEY
        })
public class ApiAccessIntegrationTest {

    static final String API_KEY = "test-service-api-key";

    @Configuration
    @ImportAutoConfiguration({
            ServletWebServerFactoryAutoConfiguration.class,
            DispatcherServletAutoConfiguration.class,
            WebMvcAutoConfiguration.class,
            HttpMessageConvertersAutoConfiguration.class,
            ErrorMvcAutoConfiguration.class,
            SecurityFilterAutoConfiguration.class
    })
    @Import({WebSecurity.class, AuthTools.class, JwtKeyProvider.class, TestApi.class})
    static class TestApplication {
        @Bean
        BCryptPasswordEncoder bCryptPasswordEncoder() {
            return new BCryptPasswordEncoder();
        }
    }

    @RestController
    static class TestApi {
        @GetMapping({"/api/projects", "/api/serverUrl", "/api/assessSIUrl"})
        public String get() {
            return "data";
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private AuthTools authTools;

    @MockBean
    private UserDetailsServiceImpl userDetailsService;

    @MockBean
    private UsersController usersController;

    @MockBean
    private UserRepository userRepository;

    @MockBean
    private RouteRepository routeRepository;

    @Before
    public void setUp() {
        AppUser user = new AppUser();
        user.setUsername("user");
        user.setAdmin(false);
        when(userRepository.findByUsername("user")).thenReturn(user);
    }

    @Test
    public void rejectsRequestsWithoutCredentials() throws Exception {
        assertEquals(401, get("/api/projects").getResponseCode());
    }

    @Test
    public void rejectsEncodedPathsWithoutCredentials() throws Exception {
        assertEquals(401, get("/api/%70rojects").getResponseCode());
        assertEquals(401, get("/%61pi/projects").getResponseCode());
        assertEquals(401, get("/%61%70%69/projects").getResponseCode());
    }

    @Test
    public void rejectsRepeatedSessionCookieWithoutToken() throws Exception {
        assertEquals(403, get("/api/projects", "Cookie", COOKIE_STRING + "=a; " + COOKIE_STRING + "=").getResponseCode());
    }

    @Test
    public void redirectsInvalidSessionCookieToLogin() throws Exception {
        assertEquals(302, get("/api/projects", "Cookie", COOKIE_STRING + "=invalid").getResponseCode());
    }

    @Test
    public void allowsApiKeyWithoutCreatingASession() throws Exception {
        HttpURLConnection response = get("/api/projects", LD_API_KEY_HEADER, API_KEY);

        assertEquals(200, response.getResponseCode());
        assertNull(response.getHeaderField("Set-Cookie"));
        // The API key only authenticates its own request
        assertEquals(401, get("/api/projects").getResponseCode());
    }

    @Test
    public void allowsSessionCookie() throws Exception {
        String token = Jwts.builder().setSubject("user")
                .signWith(authTools.getSigningKey(), SignatureAlgorithm.HS512).compact();

        assertEquals(200, get("/api/projects", "Cookie", COOKIE_STRING + "=" + token).getResponseCode());
    }

    @Test
    public void allowsPublicEndpoints() throws Exception {
        assertEquals(200, get("/api/serverUrl").getResponseCode());
        assertEquals(200, get("/api/assessSIUrl").getResponseCode());
    }

    @Test
    public void keepsTheStatusOfApiErrors() throws Exception {
        assertEquals(404, get("/api/unknown", LD_API_KEY_HEADER, API_KEY).getResponseCode());
    }

    @Test
    public void apiKeyOnlyGivesAccessToTheApi() throws Exception {
        assertEquals(403, get("/users", LD_API_KEY_HEADER, API_KEY).getResponseCode());
    }

    private HttpURLConnection get(String path, String... header) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL("http://localhost:" + port + path).openConnection();
        connection.setInstanceFollowRedirects(false);
        if (header.length == 2) {
            connection.setRequestProperty(header[0], header[1]);
        }
        return connection;
    }
}
