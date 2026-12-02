package io.github.blakedunaway.billing.service;

import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.net.Webhook;
import io.github.blakedunaway.billing.model.StripeEvent;
import io.github.blakedunaway.billing.model.StripeEventMetaData;
import io.github.blakedunaway.billing.service.handler.StripeEventHandler;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
@Slf4j
public class StripeWebhookService {

    private final StripeEventService stripeEventService;

    private final List<StripeEventHandler<?>> eventHandlers;

    @Value("${stripe.webhook-secret}")
    private String stripeWebhookSecret;

    public HttpStatus handleStripeEvent(final String payload, final String signatureHeader) {
        if (StringUtils.isBlank(signatureHeader) || StringUtils.isBlank(payload)) {
            return HttpStatus.BAD_REQUEST;
        }
        try {
            final Event event = Webhook.constructEvent(payload, signatureHeader, stripeWebhookSecret);
            final StripeEventHandler<?> handler = this.dispatch(event.getType());
            if (handler == null) {
                return HttpStatus.OK;
            }
            final StripeEvent existing = stripeEventService.findById(event.getId());
            if (existing != null && existing.isProcessed()) {
                return HttpStatus.OK;
            }
            if (existing == null) {
                stripeEventService.saveIfAbsent(StripeEvent.of(event, payload));
            }
            final StripeEventMetaData metaData = StripeEventMetaData.from(event);
            handler.handle(metaData);
            return HttpStatus.OK;
        } catch (SignatureVerificationException e) {
            return HttpStatus.BAD_REQUEST;
        } catch (Exception e) {
            log.error("Unable to receive Stripe webhook.", e);
            return HttpStatus.INTERNAL_SERVER_ERROR;
        }
    }

    private StripeEventHandler<?> dispatch(final String eventType) {
        for (final StripeEventHandler<?> handler : eventHandlers) {
            if (handler.supportsEventType(eventType)) {
                return handler;
            }
        }
        return null;
    }
}
