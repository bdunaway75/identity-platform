package io.github.blakedunaway.billing.service

import com.stripe.StripeClient
import com.stripe.exception.ApiConnectionException
import com.stripe.exception.InvalidRequestException
import com.stripe.model.Customer
import com.stripe.param.CustomerCreateParams
import com.stripe.net.RequestOptions
import com.stripe.service.CustomerService
import com.stripe.service.V1Services
import io.github.blakedunaway.authserver.business.model.user.PlatformUser
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService
import io.github.blakedunaway.authserver.business.service.UserService
import io.github.blakedunaway.billing.model.StripeCustomer
import org.springframework.test.util.ReflectionTestUtils
import spock.lang.Specification

class StripeCustomerResolutionSpec extends Specification {
    StripeClient client = Mock()
    V1Services v1 = Mock()
    CustomerService remoteCustomers = Mock()
    StripeCustomerService customers = Mock()
    StripeService stripe = new StripeService(client, customers, Mock(PlatformUserTierService), Mock(UserService), Mock(StripeEventClaimManager))
    def user = PlatformUser.from(UUID.randomUUID()).email('subscriber@example.com').passwordHash('$argon2-test').build()
    def existing = StripeCustomer.builder().platformUserId(user.id).stripeCustomerId('cus_old').build()

    def setup() {
        client.v1() >> v1
        v1.customers() >> remoteCustomers
        customers.findByPlatformUserId(user.id) >> existing
    }

    def 'an existing Stripe customer is reused'() {
        when:
        def result = ReflectionTestUtils.invokeMethod(stripe, 'getOrCreateCustomer', user)

        then:
        1 * remoteCustomers.retrieve('cus_old') >> new Customer(id: 'cus_old')
        0 * remoteCustomers.create(_, _)
        0 * customers.save(_)
        result.is(existing)
    }

    def 'a deleted or missing customer is replaced and its mapping saved'() {
        when:
        def result = ReflectionTestUtils.invokeMethod(stripe, 'getOrCreateCustomer', user)

        then:
        1 * remoteCustomers.retrieve('cus_old') >> {
            if (missing) {
                throw new InvalidRequestException('No such customer', 'id', 'req_test', 'resource_missing', 404, null)
            }
            new Customer(id: 'cus_old', deleted: true)
        }
        1 * remoteCustomers.create(_ as CustomerCreateParams, { RequestOptions options ->
            options.idempotencyKey == "stripe-customer-${user.id}-replace-cus_old"
        }) >> new Customer(id: 'cus_new')
        1 * customers.save({ it.platformUserId == user.id && it.stripeCustomerId == 'cus_new' }) >> { StripeCustomer customer -> customer }
        result.stripeCustomerId == 'cus_new'

        where:
        missing << [false, true]
    }

    def 'lookup failures do not create a replacement customer'() {
        when:
        ReflectionTestUtils.invokeMethod(stripe, 'getOrCreateCustomer', user)

        then:
        1 * remoteCustomers.retrieve('cus_old') >> { throw failure }
        def exception = thrown(java.lang.reflect.UndeclaredThrowableException)
        exception.cause.is(failure)
        0 * remoteCustomers.create(_, _)
        0 * customers.save(_)

        where:
        failure << [new ApiConnectionException('Connection failed'),
                    new InvalidRequestException('Invalid request', 'id', 'req_test', 'parameter_invalid_empty', 400, null)]
    }
}
