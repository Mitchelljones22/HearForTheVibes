package com.hereforthevibes.backend.profile;

import com.hereforthevibes.backend.common.AppTime;
import com.hereforthevibes.backend.emailchange.EmailChangeService;
import com.hereforthevibes.backend.notification.NotificationPreferencesService;
import com.hereforthevibes.backend.password.IncorrectPasswordException;
import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;

/** Reads and updates the logged-in user's own profile. The user ID always comes from the session. */
@Service
public class ProfileService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailChangeService emailChangeService;
    private final NotificationPreferencesService notificationPreferences;
    private final AppTime time;

    public ProfileService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                          EmailChangeService emailChangeService,
                          NotificationPreferencesService notificationPreferences, AppTime time) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailChangeService = emailChangeService;
        this.notificationPreferences = notificationPreferences;
        this.time = time;
    }

    @Transactional(readOnly = true)
    public ProfileResponse view(Long userId) {
        return toResponse(load(userId));
    }

    /**
     * Saves the name and phone right away. A new email needs the current password and is only
     * requested here: it takes effect once the link emailed to it is opened (EmailChangeService).
     * Returns the profile as saved, with the requested email as pendingEmail.
     */
    @Transactional
    public ProfileResponse update(Long userId, UpdateProfileRequest request) {
        User user = load(userId);
        boolean emailChanging = !request.email().equals(user.getEmail());

        if (emailChanging) requireCurrentPassword(user, request.currentPassword());
        rejectConflicts(user.getId(), request, emailChanging);

        user.setFirstName(request.firstName());
        user.setLastName(request.lastName());
        user.setPhoneNumber(request.phone());
        userRepository.flush();
        if (emailChanging) emailChangeService.requestChange(user, request.email());

        return toResponse(user);
    }

    private User load(Long userId) {
        return userRepository.findById(userId).orElseThrow(AccountNotFoundException::new);
    }

    private void requireCurrentPassword(User user, String currentPassword) {
        if (currentPassword == null || currentPassword.isEmpty()) throw new CurrentPasswordRequiredException();
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IncorrectPasswordException();
        }
    }

    private void rejectConflicts(Long userId, UpdateProfileRequest request, boolean emailChanging) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (emailChanging && userRepository.existsByEmailIgnoreCaseAndIdNot(request.email(), userId)) {
            errors.put("email", "Email already registered.");
        }
        if (userRepository.existsByPhoneNumberAndIdNot(request.phone(), userId)) {
            errors.put("phone", "Phone number already registered.");
        }
        if (!errors.isEmpty()) throw new ProfileConflictException(errors);
    }

    private ProfileResponse toResponse(User user) {
        return new ProfileResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getPhoneNumber(),
                iso(time.dateOf(user.getCreatedAt())),
                iso(time.dateOf(user.getPasswordChangedAt())),
                emailChangeService.pendingEmail(user.getId()).orElse(null),
                notificationPreferences.get(user.getId()));
    }

    private static String iso(LocalDate date) {
        return date == null ? null : date.toString();
    }
}
