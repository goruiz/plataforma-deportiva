package com.platform.backend.modules.users.presentation.requests.RegisterRequest;

import com.platform.backend.shared.infraestructure.security.password.PasswordPolicy;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.time.LocalDate;

@Data
public class RegisterRequest {

    @NotBlank
    @Email
    @Size(max = 255)
    private String email;

    @NotBlank
    @Size(min = PasswordPolicy.MIN_LENGTH, max = PasswordPolicy.MAX_LENGTH)
    private String password;

    // Optional: the open registration only asks for credentials (the profile is completed afterwards), but whoever
    // registers with a team invitation already gives their name. Same limit as the columns of the player they become.
    @Size(max = 100)
    private String firstName;

    @Size(max = 100)
    private String lastName;

    // The gender is optional (the app asks for it when the profile is completed). The birth date is mandatory when
    // registering: it decides who may hold an account ({@code AccountAgePolicy}), and a category may depend on it.

    /** {@code MALE} or {@code FEMALE}. */
    @Size(max = 10)
    private String gender;

    @NotNull
    @Past
    private LocalDate birthDate;

    /** The minor declares having a parent's or legal guardian's authorization; only asked below a certain age. */
    private Boolean guardianConsent;
}