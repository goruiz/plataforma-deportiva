package com.platform.backend.shared.infraestructure.email;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

@Service
@RequiredArgsConstructor
public class EmailService {

    private static final Logger LOGGER = LoggerFactory.getLogger(EmailService.class);
    private static final String PASSWORD_RESET_SUBJECT = "Restablece tu contraseña de De Rebote";

    private final JavaMailSender mailSender;

    @Value("${spring.mail.from}")
    private String fromEmail;

    @Value("${app.frontend.url}")
    private String frontendUrl;

    @Value("${app.panel.url}")
    private String panelUrl;

    @Value("${app.mobile.deep-link-scheme:derebote}")
    private String mobileDeepLinkScheme;

    @Value("${app.security.password-reset-expiration-minutes:30}")
    private long passwordResetExpirationMinutes;

    @Value("${app.security.email-verification-expiration-hours:48}")
    private long emailVerificationExpirationHours;

    public void sendTeamInvitation(String to, String playerName, String teamName) {
        sendHtmlEmail(to,
                "Invitación al equipo " + teamName,
                buildTeamInvitationHtml(playerName, teamName));
    }

    public void sendRegistrationInvitation(String to, String teamName, String token) {
        String registrationUrl = webLink("/register?inviteToken=", token);
        sendHtmlEmail(to,
                "Únete a " + teamName + " en De Rebote",
                buildRegistrationInvitationHtml(teamName, registrationUrl));
    }

    public void sendPasswordReset(String to, String firstName, String token) {
        String resetUrl = webLink("/reset-password?token=", token);
        String mobileResetUrl = mobileDeepLinkScheme + "://reset-password?token=" + token;
        sendHtmlEmail(to,
                PASSWORD_RESET_SUBJECT,
                buildPasswordResetHtml(firstName, resetUrl, mobileResetUrl));
    }

    /**
     * For the request of a reset, which must answer alike whether the account exists or not: waiting for the mail
     * server only when it exists would tell them apart by the time. A failure is logged, nobody is waiting for it.
     */
    @Async
    public void sendPasswordResetInBackground(String to, String firstName, String token) {
        logDeliveryFailure(() -> sendPasswordReset(to, firstName, token));
    }

    /** For administrators: the app refuses them, so their link opens the panel. */
    @Async
    public void sendPanelPasswordResetInBackground(String to, String firstName, String token) {
        String resetUrl = link(panelUrl, "/reset-password?token=", token);
        String html = buildPanelPasswordResetHtml(firstName, resetUrl);
        logDeliveryFailure(() -> sendHtmlEmail(to, PASSWORD_RESET_SUBJECT, html));
    }

    private void logDeliveryFailure(Runnable delivery) {
        try {
            delivery.run();
        } catch (EmailDeliveryException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            LOGGER.error("Password reset email delivery failed ({})", cause.getClass().getSimpleName());
        }
    }

    public void sendEmailVerification(String to, String firstName, String token) {
        String verificationUrl = webLink("/verify-email?token=", token);
        String mobileVerificationUrl = mobileDeepLinkScheme + "://verify-email?token=" + token;
        sendHtmlEmail(to,
                "Confirma tu correo en De Rebote",
                buildEmailVerificationHtml(firstName, verificationUrl, mobileVerificationUrl));
    }

    public void sendUserCreatedWithTemporaryPassword(String to, String firstName, String temporaryPassword) {
        sendHtmlEmail(to,
                "Tu cuenta en De Rebote",
                buildUserCreatedHtml(firstName, to, temporaryPassword));
    }

    private String webLink(String pathAndQuery, String token) {
        return link(frontendUrl, pathAndQuery, token);
    }

    private String link(String baseUrl, String pathAndQuery, String token) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + pathAndQuery + token;
    }

    private void sendHtmlEmail(String to, String subject, String htmlBody) {
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            helper.setFrom(fromEmail);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(htmlBody, true);
            mailSender.send(message);
        } catch (MessagingException | MailException e) {
            throw new EmailDeliveryException("Could not send email", e);
        }
    }

    private String buildTeamInvitationHtml(String playerName, String teamName) {
        return """
                <html>
                <body style="font-family: Arial, sans-serif; color: #333;">
                  <h2>¡Hola, %s!</h2>
                  <p>Has sido invitado a unirte al equipo <strong>%s</strong>.</p>
                  <p>Inicia sesión en la plataforma para aceptar la invitación.</p>
                  <br/>
                  <p>De Rebote</p>
                </body>
                </html>
                """.formatted(HtmlUtils.htmlEscape(playerName), HtmlUtils.htmlEscape(teamName));
    }

    private String buildRegistrationInvitationHtml(String teamName, String registrationUrl) {
        return """
                <html>
                <body style="font-family: Arial, sans-serif; color: #333;">
                  <h2>¡Te han invitado a De Rebote!</h2>
                  <p>Has sido invitado a unirte al equipo <strong>%s</strong>.</p>
                  <p>Completa tu registro haciendo clic en el botón:</p>
                  <a href="%s"
                     style="display:inline-block;padding:12px 24px;background:#1976D2;color:#fff;
                            text-decoration:none;border-radius:4px;font-weight:bold;">
                    Registrarme
                  </a>
                  <br/><br/>
                  <p>Si el botón no funciona, copia este enlace en tu navegador:</p>
                  <p>%s</p>
                  <br/>
                  <p>De Rebote</p>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(teamName),
                HtmlUtils.htmlEscape(registrationUrl),
                HtmlUtils.htmlEscape(registrationUrl));
    }

    private String buildUserCreatedHtml(String firstName, String loginEmail, String temporaryPassword) {
        return """
                <html>
                <body style="font-family: Arial, sans-serif; color: #333;">
                  <h2>¡Hola, %s!</h2>
                  <p>Se ha creado tu cuenta en <strong>De Rebote</strong>.</p>
                  <p>Para iniciar sesión usa estos datos:</p>
                  <p>
                    Correo: <strong>%s</strong><br/>
                    Contraseña temporal:
                    <strong style="font-family: monospace; font-size: 16px;">%s</strong>
                  </p>
                  <p>Esta contraseña fue generada automáticamente. No la compartas con nadie.</p>
                  <br/>
                  <p>De Rebote</p>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(firstName),
                HtmlUtils.htmlEscape(loginEmail),
                HtmlUtils.htmlEscape(temporaryPassword));
    }

    private String buildPasswordResetHtml(String firstName, String resetUrl, String mobileResetUrl) {
        return """
                <html>
                <body style="font-family: Arial, sans-serif; color: #333;">
                  <h2>Hola, %s</h2>
                  <p>Recibimos una solicitud para restablecer la contraseña de tu cuenta.</p>
                  <p>El enlace solo se puede usar una vez y vence en %d minutos.</p>
                  <a href="%s"
                     style="display:inline-block;padding:12px 24px;background:#1976D2;color:#fff;
                            text-decoration:none;border-radius:4px;font-weight:bold;">
                  Abrir en la aplicación
                  </a>
                  <br/><br/>
                <p>También puedes restablecerla en la versión web:</p>
                <p><a href="%s">%s</a></p>
                  <p>Si no solicitaste este cambio, puedes ignorar este correo.</p>
                  <br/>
                  <p>De Rebote</p>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(firstName == null ? "" : firstName),
                passwordResetExpirationMinutes,
                HtmlUtils.htmlEscape(mobileResetUrl),
                HtmlUtils.htmlEscape(resetUrl),
                HtmlUtils.htmlEscape(resetUrl));
    }

    private String buildPanelPasswordResetHtml(String firstName, String resetUrl) {
        return """
                <html>
                <body style="font-family: Arial, sans-serif; color: #333;">
                  <h2>Hola, %s</h2>
                  <p>Recibimos una solicitud para restablecer la contraseña de tu cuenta de administrador.</p>
                  <p>El enlace solo se puede usar una vez y vence en %d minutos.</p>
                  <a href="%s"
                     style="display:inline-block;padding:12px 24px;background:#1976D2;color:#fff;
                            text-decoration:none;border-radius:4px;font-weight:bold;">
                  Restablecer contraseña
                  </a>
                  <br/><br/>
                  <p>Si el botón no funciona, copia este enlace en tu navegador:</p>
                  <p>%s</p>
                  <p>Si no solicitaste este cambio, puedes ignorar este correo.</p>
                  <br/>
                  <p>De Rebote</p>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(firstName == null ? "" : firstName),
                passwordResetExpirationMinutes,
                HtmlUtils.htmlEscape(resetUrl),
                HtmlUtils.htmlEscape(resetUrl));
    }

    private String buildEmailVerificationHtml(String firstName, String verificationUrl, String mobileVerificationUrl) {
        return """
                <html>
                <body style="font-family: Arial, sans-serif; color: #333;">
                  <h2>Hola, %s</h2>
                  <p>Confirma tu correo para unirte a equipos desde De Rebote.</p>
                  <p>El enlace vence en %d horas.</p>
                  <a href="%s"
                     style="display:inline-block;padding:12px 24px;background:#1976D2;color:#fff;
                            text-decoration:none;border-radius:4px;font-weight:bold;">
                  Confirmar en la aplicación
                  </a>
                  <br/><br/>
                  <p>También puedes confirmarlo en la versión web:</p>
                  <p><a href="%s">%s</a></p>
                  <p>Si no creaste esta cuenta, puedes ignorar este correo.</p>
                  <br/>
                  <p>De Rebote</p>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(firstName == null ? "" : firstName),
                emailVerificationExpirationHours,
                HtmlUtils.htmlEscape(mobileVerificationUrl),
                HtmlUtils.htmlEscape(verificationUrl),
                HtmlUtils.htmlEscape(verificationUrl));
    }
}
