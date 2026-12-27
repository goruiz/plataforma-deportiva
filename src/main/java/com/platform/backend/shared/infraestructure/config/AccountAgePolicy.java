package com.platform.backend.shared.infraestructure.config;

import com.platform.backend.shared.domain.exception.PersonalDataError;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.Period;

/**
 * Who may hold an account: nobody under {@code app.accounts.minimum-age}, and whoever is under
 * {@code app.accounts.guardian-consent-age} only with a parent's or legal guardian's authorization. The mobile app
 * repeats both ages ({@code AppConfig}): change them together.
 */
@Component
public class AccountAgePolicy {

    private static final String BIRTH_DATE_FIELD = "birthDate";

    private final int minimumAge;
    private final int guardianConsentAge;

    public AccountAgePolicy(@Value("${app.accounts.minimum-age:13}") int minimumAge,
                            @Value("${app.accounts.guardian-consent-age:15}") int guardianConsentAge) {
        this.minimumAge = minimumAge;
        this.guardianConsentAge = guardianConsentAge;
    }

    /**
     * Refuses on the birth date field. A null birth date says nothing: whether it is mandatory is up to each request.
     */
    public void requireAllowed(LocalDate birthDate, boolean hasGuardianConsent) {
        if (birthDate == null) {
            return;
        }
        if (ageOf(birthDate) < minimumAge) {
            throw refusal(PersonalDataError.BELOW_MINIMUM_AGE);
        }
        if (needsGuardianConsent(birthDate) && !hasGuardianConsent) {
            throw refusal(PersonalDataError.GUARDIAN_CONSENT_REQUIRED);
        }
    }

    public boolean needsGuardianConsent(LocalDate birthDate) {
        return birthDate != null && ageOf(birthDate) < guardianConsentAge;
    }

    private int ageOf(LocalDate birthDate) {
        return Period.between(birthDate, LocalDate.now()).getYears();
    }

    private FieldValidationException refusal(PersonalDataError error) {
        return new FieldValidationException(BIRTH_DATE_FIELD, error.name());
    }
}
