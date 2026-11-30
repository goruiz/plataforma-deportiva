package com.platform.backend.shared.infraestructure.exceptions;

import com.platform.backend.shared.domain.exception.GenericErrorMessage;
import com.platform.backend.shared.presentation.responses.ApiResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** A client mistake is a 4xx and an unexpected failure is a 500 that says nothing of its cause. */
class GlobalExceptionTest {

    private static final String INTERNAL_DETAIL = "relation \"users\" does not exist at /srv/app/Secret.java";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new StubController())
                .setControllerAdvice(new GlobalException())
                .build();
    }

    @Test
    void unexpectedFailure_whenAnythingBreaks_thenTheAnswerIsAGenericServerErrorWithoutTheCause() throws Exception {
        mockMvc.perform(get("/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.message").value(GenericErrorMessage.INTERNAL_ERROR.getText()))
                .andExpect(result -> assertThat(result.getResponse().getContentAsString()).doesNotContain(INTERNAL_DETAIL));
    }

    @Test
    void malformedJson_whenTheBodyCannotBeRead_thenItIsABadRequest() throws Exception {
        mockMvc.perform(post("/echo").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(GenericErrorMessage.BODY_UNREADABLE.getText()));
    }

    @Test
    void wrongMethod_whenTheResourceDoesNotAcceptIt_thenItIsMethodNotAllowed() throws Exception {
        mockMvc.perform(put("/boom"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value(GenericErrorMessage.METHOD_NOT_ALLOWED.getText()));
    }

    @Test
    void wrongContentType_whenTheBodyIsNotJson_thenItIsUnsupportedMediaType() throws Exception {
        mockMvc.perform(post("/echo").contentType(MediaType.TEXT_PLAIN).content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.message").value(GenericErrorMessage.MEDIA_TYPE_NOT_SUPPORTED.getText()));
    }

    @Test
    void unknownPath_whenNoResourceMatches_thenItIsNotFound() {
        ResponseEntity<ApiResponse<Void>> response =
                new GlobalException().handleUnknownPath(new NoResourceFoundException(HttpMethod.GET, "/nowhere", "/nowhere"));

        assertThat(response.getStatusCode().value()).isEqualTo(404);
        assertThat(response.getBody().getMessage()).isEqualTo(GenericErrorMessage.RESOURCE_NOT_FOUND.getText());
    }

    @RestController
    static class StubController {

        @GetMapping("/boom")
        String boom() {
            throw new UnsupportedOperationException(INTERNAL_DETAIL);
        }

        @PostMapping("/echo")
        Map<String, String> echo(@RequestBody Map<String, String> body) {
            return body;
        }
    }
}
