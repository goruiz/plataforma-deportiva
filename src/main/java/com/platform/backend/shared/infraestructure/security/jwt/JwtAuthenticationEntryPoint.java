package com.platform.backend.shared.infraestructure.security.jwt;

import com.platform.backend.shared.domain.exception.GenericErrorMessage;
import com.platform.backend.shared.infraestructure.exceptions.ApiErrorWriter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * Responde 401 con el mismo formato {@code ApiResponse} del resto de la API cuando se llama a un
 * endpoint protegido sin una sesión válida (sin token, vencido o inválido). Los clientes se apoyan
 * en este 401 para cerrar la sesión; sin este entry point Spring Security respondería 403, que no
 * se distingue de "no tienes permisos".
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final ApiErrorWriter apiErrorWriter;

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        apiErrorWriter.write(response, HttpStatus.UNAUTHORIZED, GenericErrorMessage.AUTHENTICATION_REQUIRED);
    }
}
