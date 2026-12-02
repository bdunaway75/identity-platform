package io.github.blakedunaway.billing.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.stripe.Stripe
import io.github.blakedunaway.billing.model.StripeEvent
import io.github.blakedunaway.billing.service.handler.StripeEventHandler
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.http.HttpStatus
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.time.Instant

class StripeWebhookServiceSpec extends Specification {

    StripeEventService events = Mock()
    StripeEventHandler handler = Mock()
    StripeWebhookService webhook = new StripeWebhookService(events, [handler])

    def setup() {
        ReflectionTestUtils.setField(webhook, 'stripeWebhookSecret', 'test-webhook-secret')
        handler.supportsEventType('customer.subscription.created') >> true
        handler.supportsEventType('customer.subscription.updated') >> true
    }

    def 'unsupported #type returns 200 without accessing event storage'() {
        given:
        def payload = payload(type, objectType)

        when:
        def response = webhook.handleStripeEvent(payload, signature(payload))

        then:
        response == HttpStatus.OK
        0 * events._
        0 * handler.handle(_)

        where:
        type                         | objectType
        'checkout.session.completed' | 'checkout.session'
        'invoice.payment_failed'     | 'invoice'
        'customer.created'           | 'customer'
    }

    def 'supported #type returns 500 if its receipt cannot be saved'() {
        given:
        def payload = payload(type, objectType)

        when:
        def response = webhook.handleStripeEvent(payload, signature(payload))

        then:
        1 * events.saveIfAbsent(_) >> { throw new DataAccessResourceFailureException('Database unavailable') }
        0 * handler.handle(_)
        response == HttpStatus.INTERNAL_SERVER_ERROR

        where:
        type                         | objectType
        'customer.subscription.created' | 'subscription'
        'customer.subscription.updated' | 'subscription'
    }

    def 'redelivery of a stored supported event preserves its receipt and dispatches it'() {
        given:
        def payload = payload('customer.subscription.updated', 'subscription')
        events.findById('evt_unsupported') >> StripeEvent.builder().eventId('evt_unsupported')
                .eventType('customer.subscription.updated').payload(payload).receivedAt(Instant.now()).build()

        when:
        def response = webhook.handleStripeEvent(payload, signature(payload))

        then:
        response == HttpStatus.OK
        0 * events.saveIfAbsent(_)
        1 * handler.handle({ it.eventId == 'evt_unsupported' })
    }

    def 'a new supported event is saved with its original payload before dispatch'() {
        given:
        def payload = payload('customer.subscription.updated', 'subscription')

        when:
        def response = webhook.handleStripeEvent(payload, signature(payload))

        then:
        response == HttpStatus.OK
        1 * events.saveIfAbsent({ it.customerId == 'cus_customer' && it.payload == payload && !it.processed })

        then:
        1 * handler.handle({ it.eventType == 'customer.subscription.updated' })
    }

    def 'invalid signatures are rejected before accessing event storage'() {
        when:
        def response = webhook.handleStripeEvent(payload('invoice.payment_failed', 'invoice'), 'invalid')

        then:
        response == HttpStatus.BAD_REQUEST
        0 * events._
    }

    private String payload(String type, String objectType) {
        new ObjectMapper().writeValueAsString([
                id: 'evt_unsupported', object: 'event', type: type, api_version: Stripe.API_VERSION,
                data: [object: [id: 'obj_unsupported', object: objectType, customer: 'cus_customer']]])
    }

    private String signature(String payload) {
        def timestamp = Instant.now().epochSecond
        def mac = Mac.getInstance('HmacSHA256')
        mac.init(new SecretKeySpec('test-webhook-secret'.bytes, 'HmacSHA256'))
        def digest = mac.doFinal("${timestamp}.${payload}".bytes).encodeHex()
        "t=${timestamp},v1=${digest}"
    }
}
