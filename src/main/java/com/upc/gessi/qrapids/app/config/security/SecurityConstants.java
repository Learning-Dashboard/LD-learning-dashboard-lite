package com.upc.gessi.qrapids.app.config.security;

public class SecurityConstants {

	public static final long EXPIRATION_COOKIE_TIME = 900_000; // 15 minutes (in milliseconds)
	public static final long EXPIRATION_JWT_TOKEN_TIME = EXPIRATION_COOKIE_TIME;


	public static final String TOKEN_PREFIX = "Bearer "; // API header validation
	public static final String HEADER_STRING = "Authorization"; // Request header
	public static final String LD_API_KEY_HEADER = "X-LD-API-Key"; // Service-to-service API key header
	public static final String COOKIE_STRING = "xFOEto4jYAjdMeR3Pas6_"; // hashed name cookie

    /**
     * View Cosntants Handlers to display Login Window
     */
    public static final String WELCOME_VIEW_URL = "/";
    public static final String LOGIN_VIEW_URL   = "/login";

	/** Public URLs. */
	public static final String[] PUBLIC_MATCHERS = {

			// public resources

			"/icons/**",
			"/css/**",
			"/js/**",
            "/fonts/**",
			"/images/**",
			"/bootstrap.css",
			"/bootstrap.min.css",
			"/favicon.ico",
			"/styles.css",
			"/swagger-ui",
			"/swagger-ui.html",
			"/swagger-ui/**",
			"/v3/api-docs",
			"/v3/api-docs/**",
			"/swagger-resources/**",
			"/webjars/**",

			// Public routes

            "/signup",
            "/reset-password",
            "/reset-trigger",
            "/error",
            "/success",
            "/"

	};

    /** API endpoints that need neither the API key nor a session. */
    public static final String[] PUBLIC_API_MATCHERS = {
            "/api/serverUrl",
            "/api/assessSIUrl"
    };

    public static final String ROLE_USER = "USER";
    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_API = "API"; // Requests with the service-to-service API key

    /** Views for any user with a session. The rest of the views are only for administrators. */
    public static final String[] USER_MATCHERS = {
            "/home",
            "/setupUser",
            "/logout_user",
            "/DataProtection",
            "/QualityAlerts",
            "/StrategicIndicators/Current*",
            "/StrategicIndicators/Historic*",
            "/StrategicIndicators/Feedback",
            "/StrategicIndicators/FeedbackReport",
            "/DetailedStrategicIndicators/Current*",
            "/DetailedStrategicIndicators/Historic*",
            "/QualityFactors/Current*",
            "/QualityFactors/Historic*",
            "/DetailedQualityFactors/Current*",
            "/DetailedQualityFactors/Historic*",
            "/Metrics/Current*",
            "/Metrics/Historic*",
            "/QualityModelGraph",
            "/QualityModelSunburst",
            "/Products/Evaluation",
            "/Products/DetailedEvaluation",
            "/ws/**"
    };

    /** API endpoints that change data although they use GET. The final ** also covers a trailing slash. */
    public static final String[] ADMIN_API_MATCHERS = {
            "/api/*/import/**",
            "/api/strategicIndicators/fetch/**",
            "/api/strategicIndicators/assess/**",
            "/api/assessStrategicIndicators/**"
    };

}
