package com.upc.gessi.qrapids.app.config.security;

import com.upc.gessi.qrapids.app.config.libs.AuthTools;
import com.upc.gessi.qrapids.app.domain.controllers.UsersController;
import com.upc.gessi.qrapids.app.domain.models.AppUser;
import com.upc.gessi.qrapids.app.domain.repositories.AppUser.UserRepository;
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
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.junit4.SpringRunner;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.COOKIE_STRING;
import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.LD_API_KEY_HEADER;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.Mockito.when;

/** Runs the real security configuration on Tomcat, because the path decoding is done by the container. */
@RunWith(SpringRunner.class)
@SpringBootTest(classes = WebSecurityIntegrationTest.TestApplication.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "security.enable=true",
                "security.api.enable=true",
                "security.jwt.secret=aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
                "ld.api.key=" + WebSecurityIntegrationTest.API_KEY
        })
public class WebSecurityIntegrationTest {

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
        @RequestMapping("/**")
        public String any() {
            return "data";
        }

        @GetMapping("/api/missing")
        public String missing() {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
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

    @Before
    public void setUp() {
        when(userRepository.findByUsername("user")).thenReturn(new AppUser("user", "user@test", false, "hash"));
        when(userRepository.findByUsername("admin")).thenReturn(new AppUser("admin", "admin@test", true, "hash"));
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
        assertEquals(200, statusFor("user", "GET", "/api/projects"));
    }

    @Test
    public void allowsPublicEndpoints() throws Exception {
        assertEquals(200, get("/api/serverUrl").getResponseCode());
        assertEquals(200, get("/api/assessSIUrl").getResponseCode());
    }

    @Test
    public void keepsTheStatusOfApiErrors() throws Exception {
        assertEquals(404, get("/api/missing", LD_API_KEY_HEADER, API_KEY).getResponseCode());
    }

    @Test
    public void apiKeyOnlyGivesAccessToTheApi() throws Exception {
        assertEquals(403, get("/users", LD_API_KEY_HEADER, API_KEY).getResponseCode());
    }

    @Test
    public void usersCanSeeTheAssessmentAndSendFeedback() throws Exception {
        for (String path : new String[]{"/home", "/logout_user", "/DataProtection", "/QualityAlerts",
                "/StrategicIndicators/CurrentChart", "/StrategicIndicators/HistoricTable", "/StrategicIndicators/Feedback",
                "/DetailedStrategicIndicators/CurrentChartRadar", "/QualityFactors/HistoricChart",
                "/DetailedQualityFactors/CurrentTable", "/Metrics/CurrentChartGauge", "/QualityModelGraph",
                "/Products/Evaluation", "/ws/info", "/api/metrics/students", "/api/profiles/1"}) {
            assertEquals(path, 200, statusFor("user", "GET", path));
        }
        assertEquals(200, statusFor("user", "POST", "/setupUser"));
        assertEquals(200, statusFor("user", "POST", "/api/strategicIndicators/1/feedback"));
    }

    @Test
    public void usersCannotUseAdministratorViews() throws Exception {
        for (String path : new String[]{"/users", "/users/", "/%75sers", "/users/1/update", "/usergroups", "/profile",
                "/Products/Configuration", "/Iterations/Configuration", "/StrategicIndicators/New",
                "/EditStrategicIndicators/1", "/Phases", "/a/new/view"}) {
            assertRedirectedWithoutPermission("GET", path);
        }
        for (String path : new String[]{"/users", "/users/update", "/users/updateadmin", "/users/resetpassword",
                "/users/setusergroup", "/users/delete", "/usergroups/update", "/profile/update"}) {
            assertRedirectedWithoutPermission("POST", path);
        }
    }

    @Test
    public void usersCannotChangeDataThroughTheApi() throws Exception {
        assertEquals(403, statusFor("user", "PUT", "/api/allowedprojects"));
        assertEquals(403, statusFor("user", "POST", "/api/projects"));
        assertEquals(403, statusFor("user", "DELETE", "/api/projects/1"));
        assertEquals(403, statusFor("user", "GET", "/api/projects/import"));
        assertEquals(403, statusFor("user", "GET", "/api/projects/import/"));
        assertEquals(403, statusFor("user", "HEAD", "/api/projects/import"));
        assertEquals(403, statusFor("user", "GET", "/api/strategicIndicators/fetch"));
        assertEquals(403, statusFor("user", "GET", "/api/strategicIndicators/%61ssess"));
        assertEquals(403, statusFor("user", "GET", "/api/assessStrategicIndicators"));
    }

    @Test
    public void administratorsAndTheApiKeyKeepFullAccess() throws Exception {
        for (String path : new String[]{"/users", "/usergroups", "/profile", "/Iterations/Configuration",
                "/StrategicIndicators/CurrentChart", "/api/projects/import"}) {
            assertEquals(path, 200, statusFor("admin", "GET", path));
        }
        assertEquals(200, statusFor("admin", "POST", "/users/updateadmin"));
        assertEquals(200, statusFor("admin", "PUT", "/api/allowedprojects"));

        HttpURLConnection request = get("/api/projects/1", LD_API_KEY_HEADER, API_KEY);
        request.setRequestMethod("DELETE");
        assertEquals(200, request.getResponseCode());
        assertEquals(200, get("/api/projects/import", LD_API_KEY_HEADER, API_KEY).getResponseCode());
    }

    @Test
    public void rejectsSessionsOfDeletedUsers() throws Exception {
        assertEquals(302, statusFor("deleted", "GET", "/api/projects"));
    }

    private void assertRedirectedWithoutPermission(String method, String path) throws IOException {
        HttpURLConnection request = requestAs("user", method, path);
        assertEquals(path, 302, request.getResponseCode());
        assertTrue(path, request.getHeaderField("Location").endsWith("/login?error=User+does+not+have+permission"));
    }

    private int statusFor(String username, String method, String path) throws IOException {
        return requestAs(username, method, path).getResponseCode();
    }

    private HttpURLConnection requestAs(String username, String method, String path) throws IOException {
        String token = Jwts.builder().setSubject(username)
                .signWith(authTools.getSigningKey(), SignatureAlgorithm.HS512).compact();
        HttpURLConnection request = get(path, "Cookie", COOKIE_STRING + "=" + token);
        request.setRequestMethod(method);
        return request;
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
