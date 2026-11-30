package com.platform.backend.shared.infraestructure.security.jwt;

import com.platform.backend.modules.users.infrastructure.configuration.security.SecurityConfig;
import com.platform.backend.shared.domain.security.SessionChecker;
import com.platform.backend.shared.infraestructure.exceptions.ApiErrorWriter;
import com.platform.backend.shared.infraestructure.security.AccessRules;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Levanta la cadena de seguridad real ({@link SecurityConfig} + filtro JWT + entry point) con un
 * controller de mentira, para comprobar qué ve el cliente: un 401 con {@code ApiResponse} cuando la
 * sesión no es válida, y endpoints públicos que siguen funcionando aunque llegue un token viejo.
 */
@SpringJUnitWebConfig(classes = {
        SecurityConfig.class,
        JwtService.class,
        JwtAuthenticationFilter.class,
        JwtAuthenticationEntryPoint.class,
        ApiErrorWriter.class,
        JwtSecurityChainTest.StubWebConfig.class
})
// The rate limits are those of the application file: the chain must start with the limits it really has.
@TestPropertySource(locations = "file:src/main/resources/application.properties", properties = {
        "jwt.secret=test-secret-key-long-enough-for-hmac-sha-256-signing",
        "jwt.expiration=60000",
        "app.cors.allowed-origin-patterns=http://localhost:*"
})
class JwtSecurityChainTest {

    private static final String PROTECTED_PATH = "/protected";
    private static final String PUBLIC_LOGIN_PATH = "/users/auth/login";
    private static final String OWNER_ONLY_PATH = "/owner-only";
    private static final String ADMIN_ONLY_PATH = "/admin-only";

    @Value("${jwt.secret}") private String jwtSecret;
    @Autowired private WebApplicationContext webApplicationContext;
    @Autowired private JwtService jwtService;
    @Autowired private StubWebConfig.SwitchableSessionChecker sessionChecker;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        sessionChecker.open = true;
        Filter securityFilterChain = webApplicationContext.getBean("springSecurityFilterChain", Filter.class);
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(securityFilterChain)
                .build();
    }

    @Test
    void protectedEndpoint_whenThereIsNoToken_thenRespondUnauthorizedWithApiResponse() throws Exception {
        mockMvc.perform(get(PROTECTED_PATH))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void protectedEndpoint_whenTokenIsExpired_thenRespondUnauthorized() throws Exception {
        mockMvc.perform(get(PROTECTED_PATH).header("Authorization", "Bearer " + issueToken(-1_000)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void protectedEndpoint_whenTokenIsMalformed_thenRespondUnauthorized() throws Exception {
        mockMvc.perform(get(PROTECTED_PATH).header("Authorization", "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void protectedEndpoint_whenTokenIsValid_thenRespondOk() throws Exception {
        mockMvc.perform(get(PROTECTED_PATH).header("Authorization", "Bearer " + issueToken(60_000)))
                .andExpect(status().isOk());
    }

    @Test
    void publicEndpoint_whenAnExpiredTokenIsSent_thenStillRespondOk() throws Exception {
        mockMvc.perform(post(PUBLIC_LOGIN_PATH).header("Authorization", "Bearer " + issueToken(-1_000)))
                .andExpect(status().isOk());
    }

    @Test
    void ownerOnlyEndpoint_whenTheCallerIsAnOrganizationAdministrator_thenRespondForbidden() throws Exception {
        mockMvc.perform(get(OWNER_ONLY_PATH).header("Authorization",
                        "Bearer " + issueToken(60_000, Map.of("admin", true, "organizationId", UUID.randomUUID().toString()))))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerOnlyEndpoint_whenTheCallerIsAPlainAccount_thenRespondForbidden() throws Exception {
        mockMvc.perform(get(OWNER_ONLY_PATH).header("Authorization", "Bearer " + issueToken(60_000)))
                .andExpect(status().isForbidden());
    }

    @Test
    void ownerOnlyEndpoint_whenTheCallerIsThePlatformOwner_thenRespondOk() throws Exception {
        mockMvc.perform(get(OWNER_ONLY_PATH).header("Authorization",
                        "Bearer " + issueToken(60_000, Map.of("admin", true, "platformOwner", true))))
                .andExpect(status().isOk());
    }

    @Test
    void protectedEndpoint_whenTheSessionWasSignedOutOrTheAccountDeleted_thenRespondUnauthorizedEvenWithAValidToken() throws Exception {
        String token = issueToken(60_000);
        mockMvc.perform(get(PROTECTED_PATH).header("Authorization", "Bearer " + token)).andExpect(status().isOk());

        sessionChecker.open = false;

        mockMvc.perform(get(PROTECTED_PATH).header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void ownerOnlyEndpoint_whenThereIsNoToken_thenRespondUnauthorized() throws Exception {
        mockMvc.perform(get(OWNER_ONLY_PATH)).andExpect(status().isUnauthorized());
    }

    @Test
    void adminEndpoint_whenTheCallerIsAMobileAccount_thenRespondForbiddenAndAnAdministratorPasses() throws Exception {
        mockMvc.perform(get(ADMIN_ONLY_PATH).header("Authorization", "Bearer " + issueToken(60_000)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(ADMIN_ONLY_PATH).header("Authorization",
                        "Bearer " + issueToken(60_000, Map.of("admin", true, "organizationId", UUID.randomUUID().toString()))))
                .andExpect(status().isOk());
    }

    private String issueToken(long expirationMillis) {
        return issueToken(expirationMillis, Map.of());
    }

    private String issueToken(long expirationMillis, Map<String, Object> extraClaims) {
        JwtService issuer = new JwtService(new JwtProperties(jwtSecret, Duration.ofMillis(expirationMillis)));
        Map<String, Object> claims = new java.util.HashMap<>(extraClaims);
        claims.put("id", UUID.randomUUID().toString());
        return issuer.generateToken(claims, "juan@email.com");
    }

    @Configuration
    @EnableWebMvc
    static class StubWebConfig {

        @Bean
        UserDetailsService userDetailsService() {
            return new InMemoryUserDetailsManager();
        }

        @Bean
        StubController stubController() {
            return new StubController();
        }

        /** Says whether the session of any token is still open, so a test can end it. */
        @Bean
        SwitchableSessionChecker sessionChecker() {
            return new SwitchableSessionChecker();
        }

        static class SwitchableSessionChecker implements SessionChecker {

            volatile boolean open = true;

            @Override
            public boolean isSessionValid(UUID userId, Instant issuedAt) {
                return open;
            }
        }
    }

    @RestController
    public static class StubController {

        @GetMapping(PROTECTED_PATH)
        String protectedEndpoint() {
            return "ok";
        }

        @PostMapping(PUBLIC_LOGIN_PATH)
        String login() {
            return "ok";
        }

        @PreAuthorize(AccessRules.PLATFORM_OWNER_ONLY)
        @GetMapping(OWNER_ONLY_PATH)
        public String ownerOnlyEndpoint() {
            return "ok";
        }

        @PreAuthorize(AccessRules.ADMIN_ONLY)
        @GetMapping(ADMIN_ONLY_PATH)
        public String adminOnlyEndpoint() {
            return "ok";
        }
    }
}
