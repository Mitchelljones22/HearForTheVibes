package com.hereforthevibes.backend.common;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The account password rules, in one place: 8 to 1024 characters with an uppercase letter,
 * a lowercase letter, a digit and a special character. The upper limit stops huge inputs
 * from tying up the password hasher. The frontend checks the same rules.
 *
 * Each rule reports its own message, so the form can say exactly what is missing.
 */
@NotBlank(message = "Password is required.")
@Size(min = 8, max = 1024, message = "Password must be between 8 and 1024 characters.")
@Pattern(regexp = "(?s).*[A-Z].*", message = "Password must include an uppercase letter.")
@Pattern(regexp = "(?s).*[a-z].*", message = "Password must include a lowercase letter.")
@Pattern(regexp = "(?s).*[0-9].*", message = "Password must include a number.")
@Pattern(regexp = "(?s).*[^A-Za-z0-9].*", message = "Password must include a special character.")
@Constraint(validatedBy = {})
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface StrongPassword {
    String message() default "Password does not meet the requirements.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
