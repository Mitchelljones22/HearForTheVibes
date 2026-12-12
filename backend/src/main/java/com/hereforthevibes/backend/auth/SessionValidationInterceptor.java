package com.hereforthevibes.backend.auth;

import com.hereforthevibes.backend.user.User;
import com.hereforthevibes.backend.user.UserRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.util.Optional;

/**
 * Runs before every API request. Ends the session when its user no longer exists or has
 * changed their password since this session logged in, so a stolen session stops working
 * as soon as the owner resets or changes the password. Controllers then see no session
 * and answer 401 as usual.
 */
@Component
public class SessionValidationInterceptor implements HandlerInterceptor {
    private static final Logger log = LoggerFactory.getLogger(SessionValidationInterceptor.class);
    private final UserRepository userRepository;

    public SessionValidationInterceptor(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        Long userId = SessionUser.id(request);
        if (userId == null) return true;

        HttpSession session = request.getSession(false);
        Optional<User> user = userRepository.findById(userId);
        if (user.isEmpty() || !SessionUser.isCurrent(session, user.get())) {
            log.info("Ended a session for user {}: {}", userId,
                    user.isEmpty() ? "the account no longer exists" : "the password changed after it signed in");
            session.invalidate();
        }
        return true;
    }
}
