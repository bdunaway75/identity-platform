package io.github.blakedunaway.billing.api

import com.stripe.model.Subscription
import io.github.blakedunaway.authserver.business.model.user.PlatformUser
import io.github.blakedunaway.billing.service.StripeEventClaimManager
import io.github.blakedunaway.billing.service.StripeService
import io.github.blakedunaway.billing.service.StripeWebhookService
import org.springframework.test.util.ReflectionTestUtils
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import spock.lang.Specification

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get

class StripePortalReturnSpec extends Specification {
    StripeService stripe = Mock()
    StripeEventClaimManager claims = Mock()
    def controller = new PlatformUserSubscriptionController(Mock(StripeWebhookService), stripe)
    def mvc

    def setup() {
        stripe.handlePortalReturn(_) >> { callRealMethod() }
        claims.lockCustomer('cus_customer') >> true
        ReflectionTestUtils.setField(stripe, 'claimManager', claims)
        ReflectionTestUtils.setField(stripe, 'frontendOrigin', 'https://app.example.com')
        mvc = MockMvcBuilders.standaloneSetup(controller).build()
    }

    def 'a completed portal return redirects to the frontend success page'() {
        when:
        def response = mvc.perform(get('/platform/subscription/portal-return').param('subscription_id', 'sub_updated')).andReturn().response

        then:
        1 * stripe.retrieveSubscription('sub_updated') >> new Subscription(customer: 'cus_customer')
        1 * stripe.synchronizeSubscription('cus_customer')
        1 * claims.unlockCustomer('cus_customer')
        response.status == 303
        response.getHeader('Location') == 'https://app.example.com/subscriptions/success'
    }

    def 'a busy customer redirects to subscriptions with a message without releasing another thread lock'() {
        when:
        def response = mvc.perform(get('/platform/subscription/portal-return').param('subscription_id', 'sub_updated')).andReturn().response

        then:
        1 * stripe.retrieveSubscription('sub_updated') >> new Subscription(customer: 'cus_customer')
        1 * claims.lockCustomer('cus_customer') >> false
        0 * stripe.synchronizeSubscription(_)
        0 * claims.unlockCustomer(_)
        response.status == 303
        response.getHeader('Location').startsWith('https://app.example.com/subscriptions?message=')
        URLDecoder.decode(URI.create(response.getHeader('Location')).rawQuery, 'UTF-8') ==
                'message=You account is currently processing updates, check back in a few!'
    }

    def 'a processing failure redirects to subscriptions with a message and releases the customer lock'() {
        when:
        def response = mvc.perform(get('/platform/subscription/portal-return').param('subscription_id', 'sub_updated')).andReturn().response

        then:
        1 * stripe.retrieveSubscription('sub_updated') >> new Subscription(customer: 'cus_customer')
        1 * stripe.synchronizeSubscription('cus_customer') >> { throw new IllegalStateException('Database unavailable') }
        1 * claims.unlockCustomer('cus_customer')
        response.status == 303
        response.getHeader('Location').startsWith('https://app.example.com/subscriptions?message=')
        URLDecoder.decode(URI.create(response.getHeader('Location')).rawQuery, 'UTF-8') ==
                "message=We're experiencing some technical difficulties, please check back later!"
    }

    def 'a missing subscription id is rejected before contacting Stripe'() {
        when:
        def response = mvc.perform(get('/platform/subscription/portal-return')).andReturn().response

        then:
        response.status == 400
        0 * stripe._
    }

    def 'demo accounts cannot open the billing portal'() {
        given:
        def demoUser = PlatformUser.from(UUID.randomUUID()).email('demo@example.com').passwordHash('$argon2-test').isDemoUser(true).build()

        when:
        def response = controller.createSubscriptionPortalSession(demoUser, 'price_pro')

        then:
        response.statusCode.value() == 403
        0 * stripe._
    }
}
