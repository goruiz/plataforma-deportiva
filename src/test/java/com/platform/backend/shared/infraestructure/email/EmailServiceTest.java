package com.platform.backend.shared.infraestructure.email;

import jakarta.mail.BodyPart;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** What a person or a team can write is never put in a mail as markup, and a failed reset mail never reaches the caller. */
@ExtendWith(MockitoExtension.class)
class EmailServiceTest {

    private static final String SCRIPT = "<script>alert(1)</script>";

    @Mock private JavaMailSender mailSender;

    @InjectMocks
    private EmailService emailService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(emailService, "fromEmail", "no-reply@example.com");
        ReflectionTestUtils.setField(emailService, "frontendUrl", "https://app.example.com/");
        ReflectionTestUtils.setField(emailService, "panelUrl", "https://admin.example.com/");
        ReflectionTestUtils.setField(emailService, "mobileDeepLinkScheme", "derebote");
        ReflectionTestUtils.setField(emailService, "passwordResetExpirationMinutes", 30L);
        ReflectionTestUtils.setField(emailService, "emailVerificationExpirationHours", 48L);
        when(mailSender.createMimeMessage()).thenAnswer(invocation -> new MimeMessage((Session) null));
    }

    private String htmlOfTheSentMail() throws Exception {
        ArgumentCaptor<MimeMessage> sent = ArgumentCaptor.forClass(MimeMessage.class);
        verify(mailSender).send(sent.capture());
        return htmlOf(sent.getValue().getContent());
    }

    private String htmlOf(Object content) throws Exception {
        if (content instanceof Multipart multipart) {
            StringBuilder html = new StringBuilder();
            for (int index = 0; index < multipart.getCount(); index++) {
                BodyPart part = multipart.getBodyPart(index);
                html.append(htmlOf(part.getContent()));
            }
            return html.toString();
        }
        return content.toString();
    }

    @Test
    void sendTeamInvitation_whenTheNamesHaveMarkup_thenItIsEscaped() throws Exception {
        emailService.sendTeamInvitation("juan@email.com", SCRIPT, "Tigres <b>FC</b>");

        String html = htmlOfTheSentMail();
        assertThat(html).doesNotContain("<script>").doesNotContain("<b>FC</b>");
        assertThat(html).contains("&lt;script&gt;alert(1)&lt;/script&gt;").contains("Tigres &lt;b&gt;FC&lt;/b&gt;");
    }

    @Test
    void sendRegistrationInvitation_whenTheTeamNameHasMarkup_thenItIsEscapedAndTheLinkHasNoDoubleSlash() throws Exception {
        emailService.sendRegistrationInvitation("juan@email.com", SCRIPT, "token123");

        String html = htmlOfTheSentMail();
        assertThat(html).doesNotContain("<script>");
        assertThat(html).contains("https://app.example.com/register?inviteToken=token123");
    }

    @Test
    void sendPasswordReset_whenSent_thenTheWebLinkIsBuiltFromTheConfiguredUrl() throws Exception {
        emailService.sendPasswordReset("juan@email.com", "Juan", "abc");

        assertThat(htmlOfTheSentMail()).contains("https://app.example.com/reset-password?token=abc");
    }

    @Test
    void sendPanelPasswordReset_whenSent_thenTheLinkOpensThePanel() throws Exception {
        emailService.sendPanelPasswordResetInBackground("ana@email.com", "Ana", "abc");

        assertThat(htmlOfTheSentMail())
                .contains("https://admin.example.com/reset-password?token=abc")
                .doesNotContain("derebote://");
    }

    @Test
    void sendPasswordResetInBackground_whenTheMailServerFails_thenNothingReachesTheCaller() {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(MimeMessage.class));

        assertThatCode(() -> emailService.sendPasswordResetInBackground("juan@email.com", "Juan", "abc"))
                .doesNotThrowAnyException();
    }

    @Test
    void sendPasswordReset_whenTheMailServerFails_thenTheFailureIsReported() {
        doThrow(new MailSendException("smtp down")).when(mailSender).send(any(MimeMessage.class));

        org.assertj.core.api.Assertions.assertThatThrownBy(() -> emailService.sendPasswordReset("juan@email.com", "Juan", "abc"))
                .isInstanceOf(EmailDeliveryException.class);
    }
}
