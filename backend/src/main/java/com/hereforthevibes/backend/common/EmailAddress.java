package com.hereforthevibes.backend.common;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.regex.Pattern;

/**
 * A complete email address, like john@example.com. Null and blank pass, so pair it with @NotBlank.
 * The length is checked before the pattern runs, which keeps a huge input from making the
 * pattern backtrack for a long time.
 */
@Constraint(validatedBy = EmailAddress.Validator.class)
@Documented
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface EmailAddress {
    String message() default "Enter a complete email address, like john@example.com.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    /** The longest address SMTP allows. */
    int MAX_LENGTH = 320;

    class Validator implements ConstraintValidator<EmailAddress, String> {
        private static final Pattern FORMAT = Pattern.compile("^[^\\s@]+@[^\\s@]+\\.[^\\s@]{2,}$");

        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            // Blank is @NotBlank's to report, so an empty field always says "required".
            if (value == null || value.isBlank()) return true;
            return value.length() <= MAX_LENGTH && FORMAT.matcher(value).matches();
        }
    }
}
