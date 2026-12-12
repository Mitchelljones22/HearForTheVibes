package com.hereforthevibes.backend.auth;

import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
public class RegistrationService {
    private static final Logger log = LoggerFactory.getLogger(RegistrationService.class);
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public RegistrationService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public Long register(RegisterRequest request) {
        rejectDuplicates(request);
        User user = new User(request.firstName(), request.lastName(), request.email(),
                passwordEncoder.encode(request.password()), request.phone());
        try {
            Long id = userRepository.saveAndFlush(user).getId();
            log.info("Registered user {}", id);
            return id;
        } catch (DataIntegrityViolationException exception) {
            // A competing request may have saved the same email or phone after our check.
            // The repository transaction has rolled back before we query again.
            rejectDuplicates(request);
            throw exception;
        }
    }

    private void rejectDuplicates(RegisterRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        if (userRepository.existsByEmailIgnoreCase(request.email())) {
            errors.put("email", "Email already registered.");
        }
        if (userRepository.existsByPhoneNumber(request.phone())) {
            errors.put("phone", "Phone number already registered.");
        }
        if (!errors.isEmpty()) {
            // Only which fields clashed, never the email or phone number itself.
            log.info("Registration rejected: {} already registered", String.join(" and ", errors.keySet()));
            throw new RegistrationConflictException(errors);
        }
    }
}
