package com.upc.gessi.qrapids.app.config.security;

import com.upc.gessi.qrapids.app.config.libs.AuthTools;
import com.upc.gessi.qrapids.app.domain.controllers.UsersController;
import com.upc.gessi.qrapids.app.domain.repositories.AppUser.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configuration.WebSecurityConfigurerAdapter;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.authentication.www.BasicAuthenticationFilter;
import org.springframework.security.web.util.matcher.AntPathRequestMatcher;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.context.annotation.Bean;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static com.upc.gessi.qrapids.app.config.security.SecurityConstants.*;

@EnableWebSecurity
public class WebSecurity extends WebSecurityConfigurerAdapter {

	private UserDetailsService userDetailsService;
	private BCryptPasswordEncoder bCryptPasswordEncoder;

    @Autowired
    UserRepository userRepository;

    @Autowired
	UsersController usersController;

	@Autowired
	private AuthTools authTools;

	@Value("${security.enable}")
	private boolean securityEnable;

    @Value("${security.api.enable}")
    private boolean apiEnable;


	@Value("${cors.allowed.origins:}")
	private String corsAllowedOrigins;

	@Value("${cors.allowed.methods:GET,POST,PUT,PATCH,DELETE,OPTIONS}")
	private String corsAllowedMethods;

	@Value("${cors.allowed.headers:Authorization,Content-Type,X-Requested-With,Accept,Origin,X-LD-API-Key}")
	private String corsAllowedHeaders;

	@Value("${cors.exposed.headers:Authorization,Location}")
	private String corsExposedHeaders;

	@Value("${cors.allow.credentials:false}")
	private boolean corsAllowCredentials;
 
  @Value("${ld.api.key:${LD_API_KEY:}}")
  private String ldApiKey;


	public WebSecurity(UserDetailsService userDetailsService, BCryptPasswordEncoder bCryptPasswordEncoder) {
		this.userDetailsService = userDetailsService;
		this.bCryptPasswordEncoder = bCryptPasswordEncoder;
	}

	@Override
	protected void configure( HttpSecurity http ) throws Exception {

		String public_and_secure = ( this.securityEnable )? "/resources/**" : "/**";
        String[] public_api = ( this.apiEnable )? PUBLIC_API_MATCHERS : new String[0];


		http.cors().and().csrf().disable().authorizeRequests() // nosemgrep: java.spring.security.audit.spring-csrf-disabled.spring-csrf-disabled

				// View Filter's exception
				.antMatchers(HttpMethod.GET, WELCOME_VIEW_URL).permitAll()
				.antMatchers(HttpMethod.GET, LOGIN_VIEW_URL).permitAll()
				.antMatchers(PUBLIC_MATCHERS).permitAll()

                .antMatchers(public_api).permitAll()
				.antMatchers(public_and_secure).permitAll()

				// API: users can read and send feedback; administrators and the API key can do everything
				.antMatchers(ADMIN_API_MATCHERS).hasAnyRole(ROLE_ADMIN, ROLE_API)
				.antMatchers(HttpMethod.GET, "/api/**").hasAnyRole(ROLE_USER, ROLE_ADMIN, ROLE_API)
				.antMatchers(HttpMethod.POST, "/api/strategicIndicators/*/feedback").hasAnyRole(ROLE_USER, ROLE_ADMIN, ROLE_API)
				.antMatchers("/api/**").hasAnyRole(ROLE_ADMIN, ROLE_API)

				.antMatchers(USER_MATCHERS).hasAnyRole(ROLE_USER, ROLE_ADMIN)
				.anyRequest().hasRole(ROLE_ADMIN)
				.and()

				.exceptionHandling().accessDeniedHandler(WebSecurity::handleAccessDenied)
				.and()

				.addFilter(new JWTAuthenticationFilter(authenticationManager(),usersController, authTools))
				.addFilterBefore(new LdApiKeyFilter(apiEnable, ldApiKey), BasicAuthenticationFilter.class)
				.addFilter(new JWTAuthorizationFilter(authenticationManager(), userRepository, authTools ))

				// this disables session creation on Spring Security
				.sessionManagement().enableSessionUrlRewriting(false)
				.and()
				.sessionManagement().sessionCreationPolicy(SessionCreationPolicy.STATELESS);

	}

	private static void handleAccessDenied(HttpServletRequest request, HttpServletResponse response, AccessDeniedException e) throws IOException {
		if (new AntPathRequestMatcher("/api/**").matches(request)) {
			response.setStatus(HttpServletResponse.SC_FORBIDDEN);
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.getWriter().write("{\"error\":\"User does not have permission\"}");
		} else {
			response.sendRedirect("/login?error=User+does+not+have+permission");
		}
	}

	@Override
	public void configure(AuthenticationManagerBuilder auth) throws Exception {
		auth.userDetailsService(userDetailsService).passwordEncoder(bCryptPasswordEncoder);
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource() {
		final UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", buildCorsConfiguration(
				corsAllowedOrigins,
				corsAllowedMethods,
				corsAllowedHeaders,
				corsExposedHeaders,
				corsAllowCredentials));

		return source;
	}

	static CorsConfiguration buildCorsConfiguration(String allowedOrigins,
													String allowedMethods,
													String allowedHeaders,
													String exposedHeaders,
													boolean allowCredentials) {
		List<String> origins = splitCommaSeparatedValues(allowedOrigins);
		if (allowCredentials && origins.contains("*")) {
			throw new IllegalStateException("cors.allowed.origins cannot contain '*' when cors.allow.credentials=true");
		}

		CorsConfiguration configuration = new CorsConfiguration();
		configuration.setAllowedOrigins(origins);
		configuration.setAllowedMethods(splitCommaSeparatedValues(allowedMethods));
		configuration.setAllowedHeaders(splitCommaSeparatedValues(allowedHeaders));
		configuration.setExposedHeaders(splitCommaSeparatedValues(exposedHeaders));
		configuration.setAllowCredentials(allowCredentials);
		configuration.setMaxAge(3600L);
		return configuration;
	}

	static List<String> splitCommaSeparatedValues(String value) {
		if (value == null || value.trim().isEmpty()) {
			return Collections.emptyList();
		}
		return Arrays.stream(value.split(","))
				.map(String::trim)
				.filter(item -> !item.isEmpty())
				.collect(Collectors.toList());
	}
}
