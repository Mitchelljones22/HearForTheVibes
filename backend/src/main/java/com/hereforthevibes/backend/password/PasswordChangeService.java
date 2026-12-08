package com.hereforthevibes.backend.password;

import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Changes the password of a logged-in user who confirms their current password. */
@Service
public class PasswordChangeService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final PasswordUpdater passwordUpdater;

    public PasswordChangeService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                 PasswordUpdater passwordUpdater) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordUpdater = passwordUpdater;
    }

    /** Returns the updated user. */
    @Transactional
    public User changePassword(Long userId, String currentPassword, String newPassword) {
        User user = userRepository.findById(userId).orElseThrow(IncorrectPasswordException::new);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new IncorrectPasswordException();
        }
        passwordUpdater.update(user, newPassword);
        return user;
    }
}
