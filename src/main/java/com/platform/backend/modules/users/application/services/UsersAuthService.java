package com.platform.backend.modules.users.application.services;

import com.platform.backend.modules.organizations.domain.entities.OrganizationsEntity;
import com.platform.backend.modules.organizations.domain.irepositories.IOrganizationRepository;
import com.platform.backend.modules.players.domain.entities.PlayersEntity;
import com.platform.backend.modules.players.domain.irepositories.IPlayerRepository;
import com.platform.backend.modules.users.application.iservices.IAccountCapabilitiesService;
import com.platform.backend.modules.users.application.iservices.IEmailVerificationService;
import com.platform.backend.modules.users.application.iservices.IUsersAuthService;
import com.platform.backend.modules.users.application.mappers.UserMapper;
import com.platform.backend.modules.users.domain.entities.UsersEntity;
import com.platform.backend.modules.users.domain.entities.UsersRolesEntity;
import com.platform.backend.modules.users.domain.entities.PasswordResetTokenEntity;
import com.platform.backend.modules.users.domain.irepositories.IRoleRepository;
import com.platform.backend.modules.users.domain.irepositories.IUserRepository;
import com.platform.backend.modules.users.domain.irepositories.IPasswordResetTokenRepository;
import com.platform.backend.modules.users.domain.irepositories.IUsersRolesRepository;
import com.platform.backend.modules.users.domain.exception.LoginError;
import com.platform.backend.modules.users.domain.exception.PasswordChangeError;
import com.platform.backend.modules.users.domain.exception.PasswordResetError;
import com.platform.backend.modules.users.infrastructure.configuration.security.PlatformOwnerRole;
import com.platform.backend.modules.users.presentation.requests.ChangePasswordRequest.ChangePasswordRequest;
import com.platform.backend.modules.users.presentation.requests.ForgotPasswordRequest.ForgotPasswordRequest;
import com.platform.backend.modules.users.presentation.requests.LoginRequest.ClientType;
import com.platform.backend.modules.users.presentation.requests.LoginRequest.LoginRequest;
import com.platform.backend.modules.users.presentation.requests.RegisterRequest.RegisterRequest;
import com.platform.backend.modules.users.presentation.requests.ResetPasswordRequest.ResetPasswordRequest;
import com.platform.backend.modules.users.presentation.requests.UpdateProfileRequest.UpdateProfileRequest;
import com.platform.backend.modules.users.presentation.responses.AuthResponse.AuthResponse;
import com.platform.backend.modules.users.presentation.responses.RegisterResponse.RegisterResponse;
import com.platform.backend.modules.users.presentation.responses.UserResponse.UserResponse;
import com.platform.backend.modules.users.presentation.responses.UpdateProfileResponse.UpdateProfileResponse;
import com.platform.backend.shared.domain.utils.EmailNormalizer;
import com.platform.backend.shared.infraestructure.config.AccountAgePolicy;
import com.platform.backend.shared.infraestructure.config.PersonalDataValidator;
import com.platform.backend.shared.infraestructure.exceptions.FieldValidationException;
import com.platform.backend.shared.infraestructure.email.EmailService;
import com.platform.backend.shared.infraestructure.email.EmailDeliveryException;
import com.platform.backend.shared.infraestructure.security.jwt.JwtClaims;
import com.platform.backend.shared.infraestructure.security.jwt.JwtService;
import com.platform.backend.shared.infraestructure.security.token.OpaqueTokens;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UsersAuthService implements IUsersAuthService {

    private static final Logger LOGGER = LoggerFactory.getLogger(UsersAuthService.class);
    private static final int PLAYER_NAME_MAX_LENGTH = 100;

    private final IUserRepository userRepository;
    private final IPlayerRepository playerRepository;
    private final IUsersRolesRepository usersRolesRepository;
    private final IRoleRepository roleRepository;
    private final IOrganizationRepository organizationRepository;
    private final PlatformOwnerRole platformOwnerRole;
    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final IPasswordResetTokenRepository passwordResetTokenRepository;
    private final EmailService emailService;
    private final IEmailVerificationService emailVerificationService;
    private final PersonalDataValidator personalDataValidator;
    private final AccountAgePolicy accountAgePolicy;
    private final IAccountCapabilitiesService accountCapabilitiesService;

    @Value("${app.security.password-reset-expiration-minutes:30}")
    private long passwordResetExpirationMinutes;

    @Value("${app.security.admin-role-id:}")
    private String adminRoleId;

    @Value("${app.security.mobile-user-role-id:}")
    private String mobileUserRoleId;

    /**
     * Whoever registers in the app is an account (to sign in) and a player (to belong to a team) at once, with the same
     * email: the team invitations, the player's matches and the admin panel's search all find the player by it.
     * Nobody has proved yet that the email is theirs, so it is emailed a link to confirm it; until then the account
     * cannot join a team. If that email cannot be sent the registration stands: the app can ask for it again.
     */
    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest registerRequest) {
        UsersEntity savedUser = createAccountWithPlayer(registerRequest, false);
        sendVerificationLinkWithoutFailing(savedUser);
        return new RegisterResponse(issueAppSessionToken(savedUser), false);
    }

    /** For whoever already proved the email is theirs (an invitation was sent to it): no link to confirm. */
    @Override
    @Transactional
    public RegisterResponse registerVerified(RegisterRequest registerRequest) {
        UsersEntity savedUser = createAccountWithPlayer(registerRequest, true);
        return new RegisterResponse(issueAppSessionToken(savedUser), true);
    }

    /** Whoever registers is a plain app account: neither an administrator nor the platform owner. */
    private String issueAppSessionToken(UsersEntity user) {
        return issueSession(user, ClientType.MOBILE_APP, false, false).getToken();
    }

    private UsersEntity createAccountWithPlayer(RegisterRequest registerRequest, boolean emailVerified) {
        String email = EmailNormalizer.normalize(registerRequest.getEmail());
        if (userRepository.existsByEmail(email) || playerRepository.existsByEmail(email)) {
            throw new DataIntegrityViolationException("Email already in use");
        }
        personalDataValidator.requireValid(registerRequest.getGender(), registerRequest.getBirthDate());
        boolean hasGuardianConsent = Boolean.TRUE.equals(registerRequest.getGuardianConsent());
        accountAgePolicy.requireAllowed(registerRequest.getBirthDate(), hasGuardianConsent);
        UsersEntity newUser = userMapper.toEntity(registerRequest);
        recordGuardianConsent(newUser, registerRequest.getBirthDate());
        newUser.setEmail(email);
        newUser.setPassword(passwordEncoder.encode(registerRequest.getPassword()));
        if (emailVerified) {
            newUser.setEmailVerifiedAt(LocalDateTime.now());
        }
        UsersEntity savedUser = userRepository.save(newUser);
        assignMobileUserRole(savedUser);
        playerRepository.save(buildPlayerOf(savedUser));
        return savedUser;
    }

    /** Only after the age was accepted: whoever needs an authorization and got here declared having it. */
    private void recordGuardianConsent(UsersEntity user, LocalDate birthDate) {
        if (user.getGuardianConsentAt() == null && accountAgePolicy.needsGuardianConsent(birthDate)) {
            user.setGuardianConsentAt(LocalDateTime.now());
        }
    }

    private void sendVerificationLinkWithoutFailing(UsersEntity user) {
        try {
            emailVerificationService.sendVerificationLink(user);
        } catch (EmailDeliveryException exception) {
            LOGGER.error("Verification email delivery failed for user id {} ({})",
                    user.getId(), exception.getClass().getSimpleName());
        }
    }

    /**
     * The menu is granted by role and an account with none sees it empty, so everyone who registers is a mobile-app user
     * (app.security.mobile-user-role-id, seeded by V13 with the app's menu).
     */
    private void assignMobileUserRole(UsersEntity user) {
        if (!StringUtils.hasText(mobileUserRoleId)) {
            return;
        }
        UUID roleId = UUID.fromString(mobileUserRoleId);
        roleRepository.findActiveById(roleId).ifPresentOrElse(role -> {
            UsersRolesEntity assignment = new UsersRolesEntity();
            assignment.setUser(user);
            assignment.setRole(role);
            usersRolesRepository.save(assignment);
        }, () -> LOGGER.warn("The mobile user role {} does not exist: account {} registers without a role", roleId, user.getId()));
    }

    @Override
    public AuthResponse login(LoginRequest loginRequest) {
        String email = EmailNormalizer.normalize(loginRequest.getEmail());

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(email, loginRequest.getPassword())
        );

        UsersEntity user = userRepository.findActiveByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("Invalid credentials"));
        requireNotSuspended(user);

        boolean isPlatformOwner = platformOwnerRole.isOwner(user.getId());
        boolean isAdmin = isPlatformOwner || hasAdminRole(user);
        enforceClientTypeAccess(loginRequest.getClientType(), isAdmin);
        enforceOrganizationAccess(loginRequest.getClientType(), user, isPlatformOwner);

        return issueSession(user, loginRequest.getClientType(), isAdmin, isPlatformOwner);
    }

    /**
     * The token carries the organization of the account, so a change of team only reaches a signed-in player when they
     * get a new one. A player's team changes by accepting an invitation, and the app asks for the token again then.
     */
    @Override
    @Transactional(readOnly = true)
    public AuthResponse reissueSession(String email) {
        UsersEntity user = userRepository.findActiveByEmail(EmailNormalizer.normalize(email))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        requireNotSuspended(user);

        boolean isPlatformOwner = platformOwnerRole.isOwner(user.getId());
        boolean isAdmin = isPlatformOwner || hasAdminRole(user);
        enforceClientTypeAccess(ClientType.MOBILE_APP, isAdmin);
        enforceOrganizationAccess(ClientType.MOBILE_APP, user, isPlatformOwner);

        return issueSession(user, ClientType.MOBILE_APP, isAdmin, isPlatformOwner);
    }

    /**
     * Asked after the password is checked, never before: a wrong password must answer alike for every account, or the
     * login would tell anyone which accounts are suspended.
     */
    private void requireNotSuspended(UsersEntity user) {
        if (user.isSuspended()) {
            throw new AccessDeniedException(LoginError.ACCOUNT_SUSPENDED.name());
        }
    }

    private AuthResponse issueSession(UsersEntity user, ClientType clientType, boolean isAdmin, boolean isPlatformOwner) {
        Map<String, Object> claims = new HashMap<>();
        claims.put(JwtClaims.ID, user.getId().toString());
        claims.put(JwtClaims.FIRST_NAME, user.getFirstName());
        claims.put(JwtClaims.MIDDLE_NAME, user.getMiddleName());
        claims.put(JwtClaims.LAST_NAME, user.getLastName());
        claims.put(JwtClaims.SECOND_LAST_NAME, user.getSecondLastName());
        claims.put(JwtClaims.ADMIN, isAdmin);
        claims.put(JwtClaims.PLATFORM_OWNER, isPlatformOwner);
        claims.put(JwtClaims.ORGANIZATION_ID, user.getOrganizationId() == null ? null : user.getOrganizationId().toString());
        claims.put(JwtClaims.CLIENT_TYPE, clientType.name());

        String token = jwtService.generateToken(claims, user.getEmail());
        return new AuthResponse(
                token,
                isAdmin,
                isPlatformOwner,
                user.getOrganizationId(),
                user.getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getMiddleName(),
                user.getLastName(),
                user.getSecondLastName(),
                user.isEmailVerified()
        );
    }

    /**
     * An administrator is a user with an active users_roles row pointing at the fixed admin role id configured in
     * app.security.admin-role-id — never by role name, since role names are editable, translatable data. The platform
     * owner has its own role instead and counts as an administrator without this one (see {@link #login}).
     */
    private boolean hasAdminRole(UsersEntity user) {
        if (!StringUtils.hasText(adminRoleId)) {
            return false;
        }
        return usersRolesRepository.existsActiveByUserAndRole(user.getId(), UUID.fromString(adminRoleId));
    }

    /**
     * The admin panel and the end-user mobile app share this same login endpoint,
     * so the declared clientType is what keeps each population in its own app:
     * only admins may enter through the admin panel, and admins never authenticate
     * through the mobile app.
     */
    private void enforceClientTypeAccess(ClientType clientType, boolean isAdmin) {
        if (clientType == ClientType.ADMIN_PANEL && !isAdmin) {
            throw new AccessDeniedException(LoginError.ADMIN_ACCESS_REQUIRED.name());
        }
        if (clientType == ClientType.MOBILE_APP && isAdmin) {
            throw new AccessDeniedException(LoginError.ADMIN_CANNOT_USE_MOBILE_APP.name());
        }
    }

    /**
     * Whoever is not the platform owner works for an organization, and that organization has to exist and not be
     * suspended: an administrator can only enter the panel through one, and a mobile-app account that belongs to one
     * is cut off with it. Mobile-app accounts without an organization are not affected.
     */
    private void enforceOrganizationAccess(ClientType clientType, UsersEntity user, boolean isPlatformOwner) {
        if (isPlatformOwner) {
            return;
        }
        if (user.getOrganizationId() == null) {
            if (clientType == ClientType.ADMIN_PANEL) {
                throw new AccessDeniedException(LoginError.ORGANIZATION_REQUIRED.name());
            }
            return;
        }
        OrganizationsEntity organization = organizationRepository.findActiveById(user.getOrganizationId())
                .orElseThrow(() -> new AccessDeniedException(LoginError.ORGANIZATION_NOT_FOUND.name()));
        if (organization.isSuspended()) {
            throw new AccessDeniedException(LoginError.ORGANIZATION_SUSPENDED.name());
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getCurrentAccount(String email) {
        UsersEntity user = userRepository.findActiveByEmail(EmailNormalizer.normalize(email))
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        UserResponse response = userMapper.toUserResponse(user);
        response.setCapabilities(accountCapabilitiesService.of(user.getId()).stream().map(Enum::name).sorted().toList());
        return response;
    }

    @Override
    @Transactional
    public UpdateProfileResponse updateProfile(UpdateProfileRequest request, String email) {
        UsersEntity user = userRepository.findActiveByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("User not found"));
        personalDataValidator.requireValid(request.getGender(), request.getBirthDate());
        // An authorization given before still stands: it is not asked for again on every edit.
        boolean hasGuardianConsent = user.getGuardianConsentAt() != null || Boolean.TRUE.equals(request.getGuardianConsent());
        accountAgePolicy.requireAllowed(request.getBirthDate(), hasGuardianConsent);
        recordGuardianConsent(user, request.getBirthDate());
        userMapper.updateEntity(user, request);
        UsersEntity saved = userRepository.save(user);
        syncPlayerProfile(saved);
        return userMapper.toUpdateProfileResponse(saved);
    }

    /**
     * The player is created with a stand-in name; completing the profile gives it the real one, and the gender and birth
     * date the categories ask about (the player is the one who joins a team, so it has to know them too).
     */
    private void syncPlayerProfile(UsersEntity user) {
        playerRepository.findByEmail(user.getEmail())
                .filter(player -> player.getDeletedAt() == null)
                .ifPresent(player -> {
                    player.setFirstName(playerFirstNameOf(user));
                    player.setLastName(playerLastNameOf(user));
                    player.setGender(user.getGender());
                    player.setBirthDate(user.getBirthDate());
                    playerRepository.save(player);
                });
    }

    private PlayersEntity buildPlayerOf(UsersEntity user) {
        PlayersEntity player = new PlayersEntity();
        player.setEmail(user.getEmail());
        player.setFirstName(playerFirstNameOf(user));
        player.setLastName(playerLastNameOf(user));
        player.setGender(user.getGender());
        player.setBirthDate(user.getBirthDate());
        return player;
    }

    /** A player always has a name but an open registration only gives an email, so the part before the @ stands in until the profile is completed. */
    private String playerFirstNameOf(UsersEntity user) {
        String name = StringUtils.hasText(user.getFirstName()) ? user.getFirstName().trim() : emailLocalPart(user.getEmail());
        return fitToPlayerColumn(name);
    }

    private String playerLastNameOf(UsersEntity user) {
        return fitToPlayerColumn(user.getLastName() == null ? "" : user.getLastName().trim());
    }

    private String emailLocalPart(String email) {
        int atIndex = email.indexOf('@');
        return atIndex > 0 ? email.substring(0, atIndex) : email;
    }

    // The account allows 255 characters per name and the player 100.
    private String fitToPlayerColumn(String name) {
        return name.length() > PLAYER_NAME_MAX_LENGTH ? name.substring(0, PLAYER_NAME_MAX_LENGTH) : name;
    }

    /**
     * A wrong current password is reported as a field error (400), never as BadCredentialsException (401):
     * clients treat any 401 as an expired session and sign the user out, which a typo must not do.
     */
    @Override
    @Transactional
    public AuthResponse changePassword(ChangePasswordRequest request, String email) {
        UsersEntity user = userRepository.findActiveByEmail(email)
                .orElseThrow(() -> new BadCredentialsException("User not found"));

        if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPassword())) {
            throw fieldError(PasswordChangeError.INCORRECT_CURRENT_PASSWORD);
        }
        if (passwordEncoder.matches(request.getNewPassword(), user.getPassword())) {
            throw fieldError(PasswordChangeError.NEW_PASSWORD_SAME_AS_CURRENT);
        }

        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        user.closeOpenSessions();
        userRepository.save(user);
        return issueSessionAfterPasswordChange(user);
    }

    /** The token a stolen session still holds must stop working; the caller gets a new one in the response. */
    private AuthResponse issueSessionAfterPasswordChange(UsersEntity user) {
        boolean isPlatformOwner = platformOwnerRole.isOwner(user.getId());
        boolean isAdmin = isPlatformOwner || hasAdminRole(user);
        // Administrators can only use the panel and everybody else only the app (see enforceClientTypeAccess).
        ClientType clientType = isAdmin ? ClientType.ADMIN_PANEL : ClientType.MOBILE_APP;
        return issueSession(user, clientType, isAdmin, isPlatformOwner);
    }

    @Override
    @Transactional
    public void requestPasswordReset(ForgotPasswordRequest request) {
        passwordResetTokenRepository.deleteExpiredBefore(LocalDateTime.now());

        String email = request.getEmail().trim().toLowerCase();
        UsersEntity user = userRepository.findActiveByEmail(email).orElse(null);
        // A suspended account gets no email either, so asking for a reset can never be a way back in. The answer stays
        // the generic one: it must not reveal which accounts are suspended.
        if (user == null || user.isSuspended()) {
            return;
        }

        passwordResetTokenRepository.deleteByUserId(user.getId());
        String token = OpaqueTokens.generate();
        PasswordResetTokenEntity resetToken = new PasswordResetTokenEntity();
        resetToken.setUserId(user.getId());
        resetToken.setTokenHash(OpaqueTokens.hash(token));
        resetToken.setExpiresAt(LocalDateTime.now().plusMinutes(passwordResetExpirationMinutes));
        passwordResetTokenRepository.save(resetToken);
        sendResetLink(user, token);
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        String tokenHash = OpaqueTokens.hash(request.getToken());
        PasswordResetTokenEntity resetToken = passwordResetTokenRepository
                .findByTokenHashAndUnusedForUpdate(tokenHash)
                .filter(saved -> saved.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> invalidPasswordResetToken());

        UsersEntity user = userRepository.findActiveById(resetToken.getUserId())
                .orElseThrow(() -> invalidPasswordResetToken());
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        // Whoever asked for the reset may have lost the password because somebody else has it: close their sessions.
        user.closeOpenSessions();
        userRepository.save(user);

        resetToken.setUsedAt(LocalDateTime.now());
        passwordResetTokenRepository.save(resetToken);
        passwordResetTokenRepository.deleteByUserIdAndIdNot(user.getId(), resetToken.getId());
    }

    /** The link opens the client the account can sign in to: the panel for administrators, the app for everyone else. */
    private void sendResetLink(UsersEntity user, String token) {
        if (platformOwnerRole.isOwner(user.getId()) || hasAdminRole(user)) {
            emailService.sendPanelPasswordResetInBackground(user.getEmail(), user.getFirstName(), token);
        } else {
            emailService.sendPasswordResetInBackground(user.getEmail(), user.getFirstName(), token);
        }
    }

    private FieldValidationException invalidPasswordResetToken() {
        return new FieldValidationException("token", PasswordResetError.INVALID_OR_EXPIRED.name());
    }

    private FieldValidationException fieldError(PasswordChangeError error) {
        return new FieldValidationException(error.getFieldName(), error.name());
    }
}
