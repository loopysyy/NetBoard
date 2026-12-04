package com.example.netboard.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class UnicodeLengthValidator implements ConstraintValidator<UnicodeLength, String> {

    private int min;
    private int max;
    private boolean trim;

    @Override
    public void initialize(UnicodeLength annotation) {
        this.min = annotation.min();
        this.max = annotation.max();
        this.trim = annotation.trim();
    }

    @Override
    public boolean isValid(String value, ConstraintValidatorContext context) {
        if (value == null) {
            return min == 0;
        }
        String measured = trim ? value.strip() : value;
        int length = measured.codePointCount(0, measured.length());
        return length >= min && length <= max;
    }
}