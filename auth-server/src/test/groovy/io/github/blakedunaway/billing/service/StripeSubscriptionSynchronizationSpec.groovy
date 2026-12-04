package io.github.blakedunaway.billing.service

import com.stripe.StripeClient
import com.stripe.exception.ApiConnectionException
import io.github.blakedunaway.authserver.business.model.user.PlatformUser
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService
import io.github.blakedunaway.authserver.business.service.UserService
import io.github.blakedunaway.authserver.security.config.ResourceServerSecurityConfig
import io.github.blakedunaway.billing.model.PlatformUserTierState
import io.github.blakedunaway.billing.model.StripeCustomer
import spock.lang.Specification
import org.springframework.security.oauth2.jwt.Jwt
import org.springframework.test.util.ReflectionTestUtils

import java.time.Instant

class StripeSubscriptionSynchronizationSpec extends Specification {

    UserService users = Mock()
    StripeCustomerService customers = Mock()
    PlatformUserTierService tiers = Mock()
    StripeEventClaimManager claims = Mock()
    StripeService stripe = Spy(new StripeService(Mock(StripeClient), customers, tiers, users, claims))
    def userId = UUID.randomUUID()
    def starter = PlatformUserTier.builder().id(UUID.randomUUID()).price(0).baseTier(true).build()
    def pro = PlatformUserTier.builder().id(UUID.randomUUID()).price(15).build()
    def customer = StripeCustomer.builder().platformUserId(userId).stripeCustomerId('cus_sync').build()
    def staleUser = PlatformUser.from(userId).email('subscriber@example.com').passwordHash('$argon2-test').tier(pro)
                               .subscriptionSyncedAt(Instant.now().minusSeconds(61)).build()

    def setup() {
        ReflectionTestUtils.setField(stripe, 'subscriptionSyncIntervalMillis', 60_000L)
        customers.findByPlatformUserId(userId) >> customer
        claims.lockCustomer('cus_sync') >> true
        users.findSubscriptionSyncedAt(userId) >> staleUser.subscriptionSyncedAt
    }

    def 'an overridden synchronization interval is respected'() {
        given:
        ReflectionTestUtils.setField(stripe, 'subscriptionSyncIntervalMillis', 300_000L)

        when:
        def result = stripe.synchronizeSubscriptionIfStale(staleUser)

        then:
        result.is(staleUser)
        0 * customers.findByPlatformUserId(_)
        0 * claims.lockCustomer(_)
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
    }

    def 'recently synchronized users do not query Stripe or acquire a lock'() {
        given:
        def freshUser = PlatformUser.from(staleUser).subscriptionSyncedAt(Instant.now()).build()

        when:
        def result = stripe.synchronizeSubscriptionIfStale(freshUser)

        then:
        result.is(freshUser)
        0 * customers.findByPlatformUserId(_)
        0 * claims.lockCustomer(_)
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
    }

    def 'a stale user synchronizes without reloading the user graph'() {
        when:
        def result = stripe.synchronizeSubscriptionIfStale(staleUser)

        then:
        0 * users.loadPlatformUserById(_)
        1 * stripe.findActiveSubscriptionsByCustomerId('cus_sync') >> []
        1 * customers.findTierStateByStripeCustomerId('cus_sync') >> new PlatformUserTierState(userId, pro.id)
        1 * tiers.resolveStarterTier() >> starter
        1 * users.updatePlatformUserTier(userId, starter.id)
        1 * users.markSubscriptionSynchronized(userId)
        1 * claims.unlockCustomer('cus_sync')
        result.tier.id == starter.id
        result.subscriptionSyncedAt.isAfter(staleUser.subscriptionSyncedAt)
        result.email == staleUser.email
        result.passwordHash == staleUser.passwordHash
    }

    def 'a user without a previous sync is eligible and unchanged tiers still refresh the timestamp'() {
        given:
        def unsynced = PlatformUser.from(staleUser).tier(starter).subscriptionSyncedAt(null).build()
        users.findSubscriptionSyncedAt(userId) >> null

        when:
        stripe.synchronizeSubscriptionIfStale(unsynced)

        then:
        1 * stripe.findActiveSubscriptionsByCustomerId('cus_sync') >> []
        1 * customers.findTierStateByStripeCustomerId('cus_sync') >> new PlatformUserTierState(userId, starter.id)
        1 * tiers.resolveStarterTier() >> starter
        0 * users.updatePlatformUserTier(_, _)
        1 * users.markSubscriptionSynchronized(userId)
        1 * claims.unlockCustomer('cus_sync')
    }

    def 'a successful sync by another request is observed after acquiring the customer lock'() {
        given:
        def refreshed = PlatformUser.from(staleUser).tier(starter).subscriptionSyncedAt(Instant.now()).build()

        when:
        def result = stripe.synchronizeSubscriptionIfStale(staleUser)

        then:
        1 * users.findSubscriptionSyncedAt(userId) >> refreshed.subscriptionSyncedAt
        0 * tiers.findTierById(_)
        1 * users.loadPlatformUserById(userId) >> refreshed
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
        0 * users.markSubscriptionSynchronized(_)
        1 * claims.unlockCustomer('cus_sync')
        result.is(refreshed)
        result.tier.id == starter.id
        result.subscriptionSyncedAt == refreshed.subscriptionSyncedAt
    }

    def 'Stripe unavailability retains the known tier and timestamp and permits a subsequent retry'() {
        when:
        def first = stripe.synchronizeSubscriptionIfStale(staleUser)
        def second = stripe.synchronizeSubscriptionIfStale(staleUser)

        then:
        2 * stripe.findActiveSubscriptionsByCustomerId('cus_sync') >> { throw new ApiConnectionException('offline') }
        0 * users.updatePlatformUserTier(_, _)
        0 * users.markSubscriptionSynchronized(_)
        2 * claims.unlockCustomer('cus_sync')
        first.tier == staleUser.tier
        first.subscriptionSyncedAt == staleUser.subscriptionSyncedAt
        second.tier == staleUser.tier
        second.subscriptionSyncedAt == staleUser.subscriptionSyncedAt
    }

    def 'a busy customer waits and returns the freshly loaded user without synchronizing again'() {
        given:
        def refreshed = PlatformUser.from(staleUser).tier(starter).subscriptionSyncedAt(Instant.now()).build()

        when:
        def result = stripe.synchronizeSubscriptionIfStale(staleUser)

        then:
        1 * claims.lockCustomer('cus_sync') >> false
        1 * claims.awaitCustomerLock('cus_sync')
        1 * users.loadPlatformUserById(userId) >> refreshed
        1 * claims.unlockCustomer('cus_sync')
        0 * users.findSubscriptionSyncedAt(_)
        0 * users.updatePlatformUserTier(_, _)
        0 * users.markSubscriptionSynchronized(_)
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
        result.is(refreshed)
    }

    def 'demo users and users without a Stripe customer never query Stripe'() {
        given:
        def demo = PlatformUser.from(staleUser).isDemoUser(true).build()

        when:
        def demoResult = stripe.synchronizeSubscriptionIfStale(demo)
        def regularResult = stripe.synchronizeSubscriptionIfStale(staleUser)

        then:
        1 * customers.findByPlatformUserId(userId) >> null
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
        demoResult.is(demo)
        regularResult.is(staleUser)
    }

    def 'JWT conversion derives paid access from the synchronized tier instead of old claims'() {
        given:
        def billing = Mock(StripeService)
        def currentTier = paid ? pro : starter
        def refreshed = PlatformUser.from(staleUser).tier(currentTier).subscriptionSyncedAt(Instant.now()).build()
        def jwtBuilder = Jwt.withTokenValue('token').header('alg', 'RS256').subject(staleUser.email)
        if (claimedAuthorities != null) {
            jwtBuilder.claim('authorities', claimedAuthorities)
        }
        def jwt = jwtBuilder.build()
        def converter = new ResourceServerSecurityConfig().platformJwtAuthenticationConverter(users, billing)

        when:
        def authentication = converter.convert(jwt)

        then:
        1 * users.loadPlatformUserByEmail(staleUser.email) >> staleUser
        1 * billing.synchronizeSubscriptionIfStale(staleUser) >> refreshed
        authentication.principal.is(refreshed)
        authentication.principal.tier.id == currentTier.id
        authentication.authorities*.authority.contains('PLATFORM_TIER_PAID') == paid
        authentication.authorities*.authority.contains('ROLE_PLATFORM_USER') == (claimedAuthorities != null)

        where:
        claimedAuthorities                          | paid
        ['ROLE_PLATFORM_USER']                      | true
        ['ROLE_PLATFORM_USER', 'PLATFORM_TIER_PAID'] | false
        null                                        | true
        null                                        | false
    }
}
