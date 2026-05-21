package io.github.blakedunaway.billing.service.errors.handler;

import io.github.blakedunaway.billing.service.errors.exceptions.StripeRuntimeException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeUserNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StripeUserNotFoundErrorHandler extends StripeErrorHandler {

    private final List<Class<? extends StripeRuntimeException>> supportedExceptions = List.of(StripeUserNotFoundException.class);

    @Override
    public boolean supports(final StripeRuntimeException e) {
        return supportedExceptions.contains(e.getClass());
    }

    @Override
    protected void handle(final StripeRuntimeException failure) {
    }

}
