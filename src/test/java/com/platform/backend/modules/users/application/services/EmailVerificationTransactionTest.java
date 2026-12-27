package com.platform.backend.modules.users.application.services;

import com.platform.backend.modules.users.application.iservices.IEmailVerificationService;
import com.platform.backend.modules.users.domain.entities.UsersEntity;
import com.platform.backend.modules.users.domain.irepositories.IEmailVerificationTokenRepository;
import com.platform.backend.modules.users.domain.irepositories.IUserRepository;
import com.platform.backend.shared.infraestructure.email.EmailDeliveryException;
import com.platform.backend.shared.infraestructure.email.EmailService;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Registration catches a failed verification email so the account still stands. A mock of the service cannot tell
 * whether it does: the transaction the failure crosses could already be doomed. This one uses the real transaction rules.
 */
class EmailVerificationTransactionTest {

    @Test
    void anEmailThatCannotBeSentDoesNotUndoTheTransactionThatAskedForIt() throws SQLException {
        Connection connection = mock(Connection.class);
        DataSource dataSource = mock(DataSource.class);
        when(dataSource.getConnection()).thenReturn(connection);
        DataSourceTransactionManager transactionManager = new DataSourceTransactionManager(dataSource);
        EmailService emailService = mock(EmailService.class);
        doThrow(new EmailDeliveryException("no server", null))
                .when(emailService).sendEmailVerification(any(), any(), any());
        IEmailVerificationService service = transactional(new EmailVerificationService(mock(IUserRepository.class),
                mock(IEmailVerificationTokenRepository.class), emailService), transactionManager);

        assertThatCode(() -> new TransactionTemplate(transactionManager).executeWithoutResult(registration -> {
            try {
                service.sendVerificationLink(new UsersEntity());
            } catch (EmailDeliveryException expected) {
                // What registration does: carry on without the email.
            }
        })).doesNotThrowAnyException();

        verify(connection).commit();
    }

    private IEmailVerificationService transactional(IEmailVerificationService target,
                                                    DataSourceTransactionManager transactionManager) {
        ProxyFactory factory = new ProxyFactory(target);
        TransactionInterceptor interceptor = new TransactionInterceptor();
        interceptor.setTransactionManager(transactionManager);
        interceptor.setTransactionAttributeSource(new AnnotationTransactionAttributeSource());
        factory.addAdvice(interceptor);
        return (IEmailVerificationService) factory.getProxy();
    }
}
