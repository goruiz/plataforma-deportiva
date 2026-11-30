package com.platform.backend.shared.infraestructure.ratelimit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.backend.shared.infraestructure.exceptions.ApiErrorWriter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.context.properties.source.MapConfigurationPropertySource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Each path that can be used to guess a secret or to make the server send email has its own allowance per client. */
class LoginRateLimiterFilterTest {

    private static final String MAIN_PROPERTIES = "src/main/resources/application.properties";

    private LoginRateLimiterFilter filter;

    @BeforeEach
    void setUp() throws Exception {
        filter = new LoginRateLimiterFilter(realProperties(), new ApiErrorWriter());
    }

    /** The limits the application really runs with: the properties file is bound the way Spring Boot binds it. */
    private static RateLimitProperties realProperties() throws Exception {
        Properties properties = PropertiesLoaderUtils.loadProperties(new FileSystemResource(MAIN_PROPERTIES));
        Map<String, Object> source = new HashMap<>();
        properties.forEach((key, value) -> source.put(key.toString(), value));
        return new Binder(new MapConfigurationPropertySource(source))
                .bind("app.rate-limit", RateLimitProperties.class)
                .get();
    }

    private MockHttpServletResponse post(String path, String clientAddress) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
        request.setServletPath(path);
        request.setRemoteAddr(clientAddress);
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }

    private int statusOfPost(String path, String clientAddress) throws Exception {
        return post(path, clientAddress).getStatus();
    }

    @Test
    void properties_whenBoundFromTheApplicationFile_thenEveryEndpointHasItsLimit() throws Exception {
        RateLimitProperties properties = realProperties();

        for (RateLimitedEndpoint endpoint : RateLimitedEndpoint.values()) {
            assertThat(properties.limits()).containsKey(endpoint);
        }
        assertThat(properties.limits().get(RateLimitedEndpoint.FORGOT_PASSWORD).window()).isEqualTo(Duration.ofMinutes(15));
    }

    @Test
    void properties_whenAnEndpointHasNoLimit_thenTheStartupStops() {
        Map<RateLimitedEndpoint, RateLimitProperties.Limit> limits = new EnumMap<>(RateLimitedEndpoint.class);
        limits.put(RateLimitedEndpoint.LOGIN, new RateLimitProperties.Limit(5, Duration.ofMinutes(1)));

        assertThatThrownBy(() -> new RateLimitProperties(limits, Duration.ofMinutes(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("app.rate-limit.limits.");
    }

    @Test
    void resendVerification_whenAskedFourTimesInARow_thenTheFourthIsTooManyRequests() throws Exception {
        assertThat(statusOfPost("/users/auth/resend-verification", "10.0.0.1")).isEqualTo(200);
        assertThat(statusOfPost("/users/auth/resend-verification", "10.0.0.1")).isEqualTo(200);
        assertThat(statusOfPost("/users/auth/resend-verification", "10.0.0.1")).isEqualTo(200);

        assertThat(statusOfPost("/users/auth/resend-verification", "10.0.0.1")).isEqualTo(429);
    }

    @Test
    void joinByCode_whenAskedElevenTimesInAMinute_thenTheEleventhIsTooManyRequests() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(statusOfPost("/players/join-by-code", "10.0.0.2")).isEqualTo(200);
        }

        assertThat(statusOfPost("/players/join-by-code", "10.0.0.2")).isEqualTo(429);
    }

    @Test
    void deleteAccount_whenAskedSixTimesInAMinute_thenTheSixthIsTooManyRequests() throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(statusOfPost("/users/auth/delete-account", "10.0.0.3")).isEqualTo(200);
        }

        assertThat(statusOfPost("/users/auth/delete-account", "10.0.0.3")).isEqualTo(429);
    }

    @Test
    void register_whenAnAddressCreatesElevenAccountsInAWindow_thenTheEleventhIsTooManyRequests() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(statusOfPost("/users/auth/register", "10.0.0.6")).isEqualTo(200);
        }

        assertThat(statusOfPost("/users/auth/register", "10.0.0.6")).isEqualTo(429);
    }

    @Test
    void playerRegister_whenAnAddressRegistersElevenTimesInAWindow_thenTheEleventhIsTooManyRequests() throws Exception {
        for (int attempt = 0; attempt < 10; attempt++) {
            assertThat(statusOfPost("/players/auth/register", "10.0.0.7")).isEqualTo(200);
        }

        assertThat(statusOfPost("/players/auth/register", "10.0.0.7")).isEqualTo(429);
    }

    @Test
    void resetPassword_whenTriedSixTimesInAWindow_thenTheSixthIsTooManyRequests() throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            assertThat(statusOfPost("/users/auth/reset-password", "10.0.0.8")).isEqualTo(200);
        }

        assertThat(statusOfPost("/users/auth/reset-password", "10.0.0.8")).isEqualTo(429);
    }

    @Test
    void limits_whenTheIpDiffersOrThePathHasNoLimit_thenTheyAreNotShared() throws Exception {
        for (int attempt = 0; attempt < 3; attempt++) {
            statusOfPost("/users/auth/resend-verification", "10.0.0.4");
        }

        assertThat(statusOfPost("/users/auth/resend-verification", "10.0.0.5")).isEqualTo(200);
        assertThat(statusOfPost("/users/auth/login", "10.0.0.4")).isEqualTo(200);
        for (int attempt = 0; attempt < 30; attempt++) {
            assertThat(statusOfPost("/teams", "10.0.0.4")).isEqualTo(200);
        }
    }

    @Test
    void limits_whenTheForwardedForHeaderChanges_thenTheClientIsStillTheSameConnection() throws Exception {
        for (int attempt = 0; attempt < 5; attempt++) {
            MockHttpServletRequest request = new MockHttpServletRequest("POST", "/users/auth/login");
            request.setServletPath("/users/auth/login");
            request.setRemoteAddr("10.0.0.9");
            request.addHeader("X-Forwarded-For", "203.0.113." + attempt);
            filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        }

        MockHttpServletRequest sixth = new MockHttpServletRequest("POST", "/users/auth/login");
        sixth.setServletPath("/users/auth/login");
        sixth.setRemoteAddr("10.0.0.9");
        sixth.addHeader("X-Forwarded-For", "203.0.113.99");
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(sixth, response, new MockFilterChain());

        assertThat(response.getStatus()).isEqualTo(429);
    }

    @Test
    void limits_whenTheRequestIsNotAPost_thenItIsNeverLimited() throws Exception {
        for (int attempt = 0; attempt < 20; attempt++) {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", "/players/join-by-code");
            request.setServletPath("/players/join-by-code");
            MockHttpServletResponse response = new MockHttpServletResponse();
            filter.doFilter(request, response, new MockFilterChain());
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void tooManyRequests_whenTheLimitIsExceeded_thenTheBodyIsTheApiResponseOfTheRest() throws Exception {
        MockHttpServletResponse response = null;
        for (int attempt = 0; attempt < 6; attempt++) {
            response = post("/users/auth/login", "10.0.0.10");
        }

        JsonNode body = new ObjectMapper().readTree(response.getContentAsString());
        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(body.get("success").asBoolean()).isFalse();
        assertThat(body.get("status").asInt()).isEqualTo(429);
        assertThat(body.get("message").asText()).isNotBlank();
        assertThat(body.get("timestamp").isTextual()).isTrue();
    }

    @Test
    void cleanup_whenAClientIsIdleLongerThanItsWindow_thenItIsForgotten() throws Exception {
        Map<RateLimitedEndpoint, RateLimitProperties.Limit> limits = new EnumMap<>(RateLimitedEndpoint.class);
        for (RateLimitedEndpoint endpoint : RateLimitedEndpoint.values()) {
            limits.put(endpoint, new RateLimitProperties.Limit(5, Duration.ofMillis(20)));
        }
        filter = new LoginRateLimiterFilter(new RateLimitProperties(limits, Duration.ofMillis(10)), new ApiErrorWriter());

        statusOfPost("/users/auth/login", "10.0.0.11");
        assertThat(filter.trackedClientCount()).isEqualTo(1);

        Thread.sleep(60);
        statusOfPost("/users/auth/login", "10.0.0.12");

        assertThat(filter.trackedClientCount()).isEqualTo(1);
    }
}
