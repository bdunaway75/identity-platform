package io.github.blakedunaway.billing.service.errors.handler;

import io.github.blakedunaway.billing.service.errors.exceptions.StripeRuntimeException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class StripeErrorHandlerDispatcher {

    private final List<StripeErrorHandler> errorHandlers;

    public StripeErrorHandler dispatch(final Exception e) {
        if (!(e instanceof StripeRuntimeException failure)) {
            return null;
        }
        for (final StripeErrorHandler handler : errorHandlers) {
            if (handler.supports(failure)) {
                return handler;
            }
        }
        return null;
    }

}
