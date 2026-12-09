package io.github.blakedunaway.billing.service

import com.stripe.StripeClient
import com.stripe.exception.ApiConnectionException
import com.stripe.model.Customer
import com.stripe.model.Subscription
import com.stripe.model.SubscriptionItem
import com.stripe.model.SubscriptionItemCollection
import com.stripe.model.billingportal.Session
import com.stripe.param.CustomerCreateParams
import com.stripe.param.SubscriptionCreateParams
import com.stripe.param.billingportal.SessionCreateParams
import com.stripe.param.billingportal.SessionCreateParams.FlowData
import com.stripe.service.BillingPortalService
import com.stripe.service.CustomerService
import com.stripe.service.SubscriptionService
import com.stripe.service.V1Services
import com.stripe.service.billingportal.SessionService
import io.github.blakedunaway.authserver.business.model.user.PlatformUser
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService
import io.github.blakedunaway.authserver.business.service.UserService
import io.github.blakedunaway.billing.model.StripeCustomer
import jakarta.ws.rs.InternalServerErrorException
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

class StripePortalSessionSpec extends Specification {
    StripeClient client = Mock()
    V1Services v1 = Mock()
    CustomerService remoteCustomers = Mock()
    SubscriptionService remoteSubscriptions = Mock()
    BillingPortalService portal = Mock()
    SessionService sessions = Mock()
    StripeCustomerService customers = Mock()
    PlatformUserTierService tiers = Mock()
    StripeEventClaimManager claims = Mock()
    StripeService stripe = Spy(new StripeService(client, customers, tiers, Mock(UserService), claims))

    def base = PlatformUserTier.builder().id(UUID.randomUUID()).baseTier(true).price(0).stripePriceId('price_free').build()
    def paid = PlatformUserTier.builder().id(UUID.randomUUID()).price(15).stripePriceId('price_paid').build()
    def user = PlatformUser.from(UUID.randomUUID()).email('subscriber@example.com').passwordHash('$argon2-test').tier(base).build()
    def customer = new Customer(id: 'cus_portal', invoiceSettings: new Customer.InvoiceSettings())
    def subscription = new Subscription(id: 'sub_portal', customer: 'cus_portal',
            items: new SubscriptionItemCollection(data: [new SubscriptionItem(id: 'si_portal')]))
    def confirmation = new Session(id: 'bps_confirm', configuration: 'bpc_portal', url: 'https://billing.stripe.com/p/session/confirm')
    def paymentUpdate = new Session(id: 'bps_payment', url: 'https://billing.stripe.com/p/session/payment')
    List<SessionCreateParams> requests = []

    def setup() {
        ReflectionTestUtils.setField(stripe, 'frontendOrigin', 'https://app.example.com')
        ReflectionTestUtils.setField(stripe, 'authServerOrigin', 'https://auth.example.com')
        client.v1() >> v1
        v1.customers() >> remoteCustomers
        v1.subscriptions() >> remoteSubscriptions
        v1.billingPortal() >> portal
        portal.sessions() >> sessions
        customers.findByPlatformUserId(user.id) >> StripeCustomer.builder().platformUserId(user.id).stripeCustomerId(customer.id).build()
        remoteCustomers.retrieve(customer.id) >> customer
        claims.lockCustomer(customer.id) >> true
        tiers.resolvePlatformUserTier('price_paid') >> paid
        tiers.resolvePlatformUserTier('price_free') >> base
        tiers.resolveStarterTier() >> base
        stripe.findActiveSubscriptionsByCustomerId(customer.id) >> [subscription]
        sessions.create(_ as SessionCreateParams) >> { SessionCreateParams params ->
            requests.add(params)
            params.flowData.type == FlowData.Type.PAYMENT_METHOD_UPDATE ? paymentUpdate : confirmation
        }
    }

    def 'a paid upgrade without a saved payment method opens collection before tier confirmation'() {
        when:
        def result = stripe.createSubscriptionPortalSession(user, 'price_paid')

        then:
        result.is(paymentUpdate)
        requests*.flowData*.type == [FlowData.Type.SUBSCRIPTION_UPDATE_CONFIRM, FlowData.Type.PAYMENT_METHOD_UPDATE]
        requests[0].flowData.subscriptionUpdateConfirm.subscription == subscription.id
        requests[0].flowData.subscriptionUpdateConfirm.items[0].price == 'price_paid'
        requests[0].flowData.afterCompletion.redirect.returnUrl ==
                'https://auth.example.com/platform/subscription/portal-return?subscription_id=sub_portal'
        requests[1].customer == customer.id
        requests[1].configuration == confirmation.configuration
        requests[1].flowData.afterCompletion.redirect.returnUrl == confirmation.url
        requests[1].returnUrl == 'https://app.example.com/subscriptions'
        1 * claims.unlockCustomer(customer.id)
        0 * remoteSubscriptions.update(_, _)
    }

    def 'a usable default payment method opens tier confirmation directly'() {
        given:
        switch (paymentLocation) {
            case 'customer': customer.invoiceSettings.defaultPaymentMethod = 'pm_saved'; break
            case 'subscription': subscription.defaultPaymentMethod = 'pm_saved'; break
            case 'customer source': customer.defaultSource = 'card_saved'; break
            case 'subscription source': subscription.defaultSource = 'card_saved'; break
        }

        when:
        def result = stripe.createSubscriptionPortalSession(user, 'price_paid')

        then:
        result.is(confirmation)
        requests*.flowData*.type == [FlowData.Type.SUBSCRIPTION_UPDATE_CONFIRM]
        1 * claims.unlockCustomer(customer.id)

        where:
        paymentLocation << ['customer', 'subscription', 'customer source', 'subscription source']
    }

    def 'a downgrade to a free tier does not require collecting a payment method'() {
        given:
        def paidUser = PlatformUser.from(user).tier(paid).build()

        when:
        def result = stripe.createSubscriptionPortalSession(paidUser, 'price_free')

        then:
        result.is(confirmation)
        requests*.flowData*.type == [FlowData.Type.SUBSCRIPTION_UPDATE_CONFIRM]
        requests[0].flowData.subscriptionUpdateConfirm.items[0].price == 'price_free'
    }

    def 'a new customer gets a base subscription and payment collection before the upgrade'() {
        when:
        def result = stripe.createSubscriptionPortalSession(user, 'price_paid')

        then:
        1 * customers.findByPlatformUserId(user.id) >> null
        1 * remoteCustomers.create(_ as CustomerCreateParams, _) >> customer
        1 * customers.save({ it.platformUserId == user.id && it.stripeCustomerId == customer.id })
        1 * stripe.findActiveSubscriptionsByCustomerId(customer.id) >> []
        1 * remoteSubscriptions.create({ SubscriptionCreateParams params ->
            params.customer == customer.id && params.items[0].price == 'price_free'
        }) >> subscription
        result.is(paymentUpdate)
        requests*.flowData*.type == [FlowData.Type.SUBSCRIPTION_UPDATE_CONFIRM, FlowData.Type.PAYMENT_METHOD_UPDATE]
    }

    def 'a failure creating the payment page propagates and releases the customer lock'() {
        when:
        stripe.createSubscriptionPortalSession(user, 'price_paid')

        then:
        1 * sessions.create({ SessionCreateParams params -> params.flowData.type == FlowData.Type.PAYMENT_METHOD_UPDATE }) >> {
            throw new ApiConnectionException('Stripe unavailable')
        }
        thrown(ApiConnectionException)
        1 * claims.unlockCustomer(customer.id)
    }

    def 'a busy customer creates no portal session and does not release another claim'() {
        when:
        stripe.createSubscriptionPortalSession(user, 'price_paid')

        then:
        1 * claims.lockCustomer(customer.id) >> false
        thrown(InternalServerErrorException)
        0 * sessions.create(_)
        0 * claims.unlockCustomer(_)
    }
}
