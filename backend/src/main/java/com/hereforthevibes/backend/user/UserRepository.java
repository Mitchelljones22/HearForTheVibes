package com.hereforthevibes.backend.user;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

// Derived queries only: Spring Data binds every value as a parameter.
public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByPhoneNumber(String phoneNumber);

    /** Whether another account (not this user's) already uses the email. */
    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    /** Whether another account (not this user's) already uses the phone number. */
    boolean existsByPhoneNumberAndIdNot(String phoneNumber, Long id);
}
