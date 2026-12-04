package com.example.netboard.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Length constraint measured in Unicode code points (not UTF-16 chars), per SPEC 1.2.
 * A null value is accepted only when {@code min == 0}.
 */
@Documented
@Constraint(validatedBy = UnicodeLengthValidator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT})
@Retention(RetentionPolicy.RUNTIME)
public @interface UnicodeLength {

    int min();

    int max();

    /** Trim leading/trailing whitespace before measuring (used for title/nickname). */
    boolean trim() default false;

    String message() default "长度不合法";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}