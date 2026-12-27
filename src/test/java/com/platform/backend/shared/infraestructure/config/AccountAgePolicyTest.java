package com.platform.backend.shared.infraestructure.config;

import com.platform.backend.shared.domain.exception.PersonalDataError;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountAgePolicyTest {

    private final AccountAgePolicy policy = new AccountAgePolicy(13, 15);

    @Test
    void underTheMinimumAgeIsRefusedEvenWithAuthorization() {
        assertRefused(yearsAgo(13).plusDays(1), true, PersonalDataError.BELOW_MINIMUM_AGE);
    }

    @Test
    void thirteenAndFourteenNeedAuthorization() {
        assertRefused(yearsAgo(13), false, PersonalDataError.GUARDIAN_CONSENT_REQUIRED);
        assertRefused(yearsAgo(15).plusDays(1), false, PersonalDataError.GUARDIAN_CONSENT_REQUIRED);
        assertThatCode(() -> policy.requireAllowed(yearsAgo(14), true)).doesNotThrowAnyException();
    }

    @Test
    void fromFifteenNothingElseIsAsked() {
        assertThatCode(() -> policy.requireAllowed(yearsAgo(15), false)).doesNotThrowAnyException();
    }

    @Test
    void aBirthDateNotSentIsNotJudged() {
        assertThatCode(() -> policy.requireAllowed(null, false)).doesNotThrowAnyException();
    }

    private LocalDate yearsAgo(int years) {
        return LocalDate.now().minusYears(years);
    }

    private void assertRefused(LocalDate birthDate, boolean hasConsent, PersonalDataError reason) {
        assertThatThrownBy(() -> policy.requireAllowed(birthDate, hasConsent))
                .isInstanceOf(FieldValidationException.class)
                .satisfies(error -> assertThat(((FieldValidationException) error).getFieldErrors())
                        .containsEntry("birthDate", reason.name()));
    }
}
