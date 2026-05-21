package io.github.blakedunaway.billing.service.errors.handler;

import io.github.blakedunaway.billing.service.errors.exceptions.StripeContextException;
import io.github.blakedunaway.billing.service.errors.exceptions.StripeRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeContextErrorHandler extends StripeErrorHandler {

    private final List<Class<? extends StripeRuntimeException>> supportedExceptions = List.of(StripeContextException.class);

    @Override
    public boolean supports(final StripeRuntimeException e) {
        return supportedExceptions.contains(e.getClass());
    }

    @Override
    protected void handle(final StripeRuntimeException failure) {
    }

}
