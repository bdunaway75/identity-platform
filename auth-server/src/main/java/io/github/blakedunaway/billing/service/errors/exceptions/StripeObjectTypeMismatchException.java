package io.github.blakedunaway.billing.service.errors.exceptions;

import lombok.Getter;

@Getter
public class StripeObjectTypeMismatchException extends StripeRuntimeException {

    public StripeObjectTypeMismatchException(final String expectedType, final String actualType) {
        super("Expected type " + expectedType + " but got " + actualType);
    }

}
