package io.github.blakedunaway.billing.service

import com.fasterxml.jackson.databind.ObjectMapper
import com.stripe.Stripe
import com.stripe.exception.ApiConnectionException
import com.stripe.model.Subscription
import com.stripe.net.ApiResource
import io.github.blakedunaway.authserver.TestSpec
import io.github.blakedunaway.authserver.business.model.user.PlatformUser
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService
import io.github.blakedunaway.authserver.business.service.RegisteredClientService
import io.github.blakedunaway.authserver.business.service.UserService
import io.github.blakedunaway.authserver.config.redis.RedisStore
import io.github.blakedunaway.authserver.integration.entity.PlatformUserTierEntity
import io.github.blakedunaway.authserver.integration.entity.RegisteredClientEntity
import io.github.blakedunaway.authserver.integration.TokenSettingsJson
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserJpaRepository
import io.github.blakedunaway.authserver.integration.repository.jpa.RegisterClientJpaRepository
import jakarta.persistence.EntityManagerFactory
import org.hibernate.SessionFactory
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserTierJpaRepository
import io.github.blakedunaway.billing.model.StripeCustomer
import io.github.blakedunaway.billing.model.StripeEvent
import io.github.blakedunaway.billing.integration.repository.jpa.StripeEventJpaRepository
import io.github.blakedunaway.billing.service.errors.handler.StripeErrorHandlerDispatcher
import io.github.blakedunaway.billing.service.handler.StripeSubscriptionEventHandler
import io.github.blakedunaway.billing.validation.StripeEventContextValidator
import org.spockframework.spring.SpringBean
import org.spockframework.spring.SpringSpy
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.http.HttpStatus
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.test.util.ReflectionTestUtils
import org.springframework.transaction.support.TransactionSynchronization
import org.springframework.transaction.support.TransactionSynchronizationManager
import spock.lang.Subject

import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import java.time.Instant
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Import([UserService, PlatformUserTierService, StripeCustomerService,
        StripeEventService, StripeEventProcessor,
        StripeWebhookService, StripeSubscriptionEventHandler, StripeEventContextValidator,
        StripeEventClaimManager, StripeErrorHandlerDispatcher, StripeEventReplayJob])
class StripeSubscriptionServiceSpec extends TestSpec {

    @Autowired
    @Subject
    StripeWebhookService webhook

    @Autowired
    StripeSubscriptionEventHandler handler

    @Autowired
    StripeEventClaimManager claims

    @Autowired
    StripeEventReplayJob replayJob

    @Autowired
    StripeEventJpaRepository eventRepository

    @Autowired
    StripeCustomerService customers

    @Autowired
    EntityManagerFactory entityManagerFactory

    @Autowired
    PlatformUserJpaRepository userRepository

    @Autowired
    RegisterClientJpaRepository clientRepository

    @Autowired
    PlatformUserTierService tiers

    @Autowired
    PlatformUserTierJpaRepository tierRepository

    @SpringBean
    StripeService stripe = Mock()

    List<Map> activeSubscriptions

    @SpringSpy
    StripeEventService events

    @SpringSpy
    UserService users

    @SpringBean
    RedisStore redisStore = Mock()

    @SpringBean
    RegisteredClientService registeredClients = Mock()

    PlatformUser user

    PlatformUserTier starter

    PlatformUserTier pro

    PlatformUserTier premium

    String customerId

    String eventId

    def setup() {
        eventRepository.deleteAll()
        registeredClients.findRegisteredClientsByIds(_) >> Collections.emptySet()
        redisStore.get(_ as String) >> [:]
        def suffix = UUID.randomUUID().toString()
        starter = tier('Starter', 0, null, true)
        pro = tier('Pro', 1, 'price_pro_' + suffix)
        premium = tier('Premium', 2, 'price_premium_' + suffix)
        user = users.savePlatformUser(PlatformUser.from('subscriber-' + suffix + '@example.com')
                                                  .passwordHash('$argon2-test').tier(starter)
                                                  .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now())
                                                  .authorities { it.clear() }.registeredClientIds { it.clear() }.build())
        customerId = 'cus_' + suffix
        eventId = 'evt_' + suffix
        customers.save(StripeCustomer.builder().platformUserId(user.id).stripeCustomerId(customerId).build())
        activeSubscriptions = [subscription('sub_current', pro, 200)]
        stripe.findActiveSubscriptionsByCustomerId(customerId) >> { currentSubscriptions() }
        stripe.getPriceIdFromSubscription(_) >> { callRealMethod() }
        stripe.resolvePlatformUserTier(_) >> { String priceId -> tiers.resolvePlatformUserTier(priceId) }
        stripe.processDuplicateSubscriptions(_) >> { callRealMethod() }
    }

    def 'a synchronized Stripe price ID is persisted without changing the tier fields'() {
        given:
        def priceId = 'price_synced_' + UUID.randomUUID()

        when:
        tiers.updateStripeReferences(starter.id, priceId, 'prod_synced')

        then:
        tierRepository.findById(starter.id).orElseThrow().stripPriceId == priceId
        tierRepository.findById(starter.id).orElseThrow().stripeProductId == 'prod_synced'
        tiers.resolvePlatformUserTier(priceId).id == starter.id
        tiers.findTierById(starter.id).name == starter.name
        tiers.findTierById(starter.id).price == starter.price
    }

    def 'customer lookup loads only the billing user id and tier id in one SQL statement'() {
        given:
        def client = clientRepository.saveAndFlush(RegisteredClientEntity.create(null, 'client_' + eventId,
                LocalDateTime.now(), 'secret', LocalDateTime.now().plusDays(1), 'client', [:], TokenSettingsJson.builder().build()))
        def entity = userRepository.findById(user.id).orElseThrow()
        entity.registeredClients = [client] as Set
        userRepository.saveAndFlush(entity)
        def statistics = entityManagerFactory.unwrap(SessionFactory).statistics
        def statisticsWereEnabled = statistics.statisticsEnabled
        statistics.statisticsEnabled = true
        statistics.clear()

        when:
        def resolved = customers.findTierStateByStripeCustomerId(customerId)

        then:
        resolved.id() == user.id
        resolved.tierId() == starter.id
        statistics.prepareStatementCount == 1

        cleanup:
        statistics.statisticsEnabled = statisticsWereEnabled
    }

    def 'tier-only update uses one SQL statement and preserves user data and registered clients'() {
        given:
        def client = clientRepository.saveAndFlush(RegisteredClientEntity.create(null, 'client_' + eventId,
                LocalDateTime.now(), 'secret', LocalDateTime.now().plusDays(1), 'client', [:], TokenSettingsJson.builder().build()))
        def entity = userRepository.findById(user.id).orElseThrow()
        entity.registeredClients = [client] as Set
        userRepository.saveAndFlush(entity)
        def statistics = entityManagerFactory.unwrap(SessionFactory).statistics
        def statisticsWereEnabled = statistics.statisticsEnabled
        statistics.statisticsEnabled = true
        statistics.clear()

        when:
        users.updatePlatformUserTier(user.id, pro.id)

        then:
        statistics.prepareStatementCount == 1
        0 * users.savePlatformUser(_)

        and:
        def reloaded = users.loadPlatformUserById(user.id)
        reloaded.tier.id == pro.id
        reloaded.email == user.email
        reloaded.passwordHash == user.passwordHash
        reloaded.registeredClientIds == [client.registeredClientId] as Set
        reloaded.authorities == user.authorities

        cleanup:
        statistics.statisticsEnabled = statisticsWereEnabled
    }

    def 'updating the tier of a missing user fails instead of reporting success'() {
        when:
        users.updatePlatformUserTier(UUID.randomUUID(), pro.id)

        then:
        thrown(UsernameNotFoundException)
    }

    def 'one subscription event arriving twice concurrently is processed only once'() {
        given:
        def entered = new CountDownLatch(1)
        def release = new CountDownLatch(1)
        def workers = Executors.newFixedThreadPool(2)

        when:
        def first = workers.submit({ deliver() } as java.util.concurrent.Callable)
        assert entered.await(5, TimeUnit.SECONDS)
        def second = workers.submit({ deliver() } as java.util.concurrent.Callable)
        def secondResult = second.get(5, TimeUnit.SECONDS)
        release.countDown()
        def results = [first.get(5, TimeUnit.SECONDS), secondResult]

        then:
        results.every { it == HttpStatus.OK }
        events.findById(eventId).processed
        currentTier().id == pro.id
        1 * stripe.findActiveSubscriptionsByCustomerId(customerId) >> {
            entered.countDown()
            assert release.await(5, TimeUnit.SECONDS)
            currentSubscriptions()
        }
        1 * users.updatePlatformUserTier(user.id, pro.id)

        cleanup:
        release.countDown()
        workers.shutdownNow()
    }

    def 'out of order subscription events synchronize to the current subscription instead of their snapshots'() {
        given:
        activeSubscriptions = [subscription('sub_current', premium, 200)]
        def newerEventId = eventId + '_newer'

        when:
        def newer = deliver(newerEventId, 'customer.subscription.updated', subscription('sub_current', premium, 200))
        def older = deliver(eventId, 'customer.subscription.created', subscription('sub_current', pro, 200))

        then:
        newer == HttpStatus.OK && older == HttpStatus.OK
        currentTier().id == premium.id
        events.findById(newerEventId).processed && events.findById(eventId).processed
        1 * users.updatePlatformUserTier(user.id, premium.id)
    }

    def 'initial receipt persistence failure returns 500 without processing the subscription'() {
        when:
        def status = deliver()

        then:
        1 * events.saveIfAbsent(_ as StripeEvent) >> { throw new DataAccessResourceFailureException('Database unavailable') }
        status == HttpStatus.INTERNAL_SERVER_ERROR
        events.findById(eventId) == null
        currentTier().id == starter.id
        0 * stripe._
        0 * users.updatePlatformUserTier(_, _)
    }

    def 'completion commit failure rolls back the tier update and leaves the receipt unprocessed'() {
        when:
        deliver()

        then:
        1 * events.markProcessed(eventId) >> { failCompletionCommit() }
        currentTier().id == starter.id
        !events.findById(eventId).processed
    }

    def 'unchanged subscription tier without duplicates completes without updating'() {
        given:
        setLocalTier(pro)

        when:
        deliver()

        then:
        events.findById(eventId).processed
        currentTier().id == pro.id
        0 * users.updatePlatformUserTier(_, _)
    }

    def 'unchanged subscription tier with duplicates cleans up duplicates'() {
        given:
        setLocalTier(pro)
        addDuplicate()

        when:
        deliver()

        then:
        events.findById(eventId).processed
        1 * stripe.refundInvoice('in_sub_old')
        1 * stripe.cancelSubscription('sub_old')
        0 * users.updatePlatformUserTier(_, _)
    }

    def 'subscription tier change and duplicate cleanup update the user'() {
        given:
        addDuplicate()

        when:
        deliver()

        then:
        events.findById(eventId).processed
        currentTier().id == pro.id
        1 * users.updatePlatformUserTier(user.id, pro.id)
    }

    def 'cancellation failure after refund leaves the event unfinished and cleanup can be retried'() {
        given:
        addDuplicate()

        when:
        deliver()

        then:
        1 * stripe.refundInvoice('in_sub_old')
        1 * stripe.cancelSubscription('sub_old') >> { throw new ApiConnectionException('Cancellation unavailable') }
        !events.findById(eventId).processed
        currentTier().id == starter.id

        when:
        deliver()

        then:
        1 * stripe.refundInvoice('in_sub_old')
        1 * stripe.cancelSubscription('sub_old')
        events.findById(eventId).processed
        currentTier().id == pro.id
    }

    def 'cleanup success followed by completion failure retries without repeating completed cleanup'() {
        given:
        addDuplicate()

        when:
        deliver()

        then:
        1 * stripe.refundInvoice('in_sub_old')
        1 * stripe.cancelSubscription('sub_old')
        1 * events.markProcessed(eventId) >> { failCompletionCommit() }
        !events.findById(eventId).processed
        currentTier().id == starter.id

        when:
        activeSubscriptions = [subscription('sub_current', pro, 200)]
        deliver()

        then:
        events.findById(eventId).processed
        currentTier().id == pro.id
        0 * stripe.refundInvoice(_)
        0 * stripe.cancelSubscription(_)
    }

    def 'no active subscription and a base tier completes as a no-op'() {
        given:
        activeSubscriptions = []

        when:
        deliver()

        then:
        events.findById(eventId).processed
        currentTier().isBaseTier()
        0 * users.updatePlatformUserTier(_, _)
    }

    def 'no active subscription removes a locally paid tier'() {
        given:
        setLocalTier(pro)
        activeSubscriptions = []

        when:
        deliver()

        then:
        events.findById(eventId).processed
        currentTier().isBaseTier()
        1 * users.updatePlatformUserTier(user.id, _)
    }

    def 'replay synchronizes once per customer and completes supported backlog only'() {
        given:
        savePending(eventId, 'customer.subscription.created', Instant.now().minusSeconds(30))
        savePending(eventId + '_update', 'customer.subscription.updated', Instant.now().minusSeconds(20))
        savePending(eventId + '_unsupported', 'invoice.payment_failed', Instant.now().minusSeconds(10))
        savePending(eventId + '_other', 'invoice.payment_failed', Instant.now(), customerId + '_other')

        when:
        replayJob.replay()

        then:
        currentTier().id == pro.id
        events.findById(eventId).processed
        events.findById(eventId + '_update').processed
        events.findById(eventId + '_update').processedAt != null
        users.loadPlatformUserById(user.id).subscriptionSyncedAt != null
        !events.findById(eventId + '_unsupported').processed
        !events.findById(eventId + '_other').processed
        1 * stripe.findActiveSubscriptionsByCustomerId(customerId) >> { currentSubscriptions() }
        1 * users.updatePlatformUserTier(user.id, pro.id)

        when:
        replayJob.replay()

        then:
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
    }

    def 'replay failure leaves the whole customer backlog available for retry'() {
        given:
        savePending(eventId, 'customer.subscription.created', Instant.now().minusSeconds(30))
        savePending(eventId + '_update', 'customer.subscription.updated', Instant.now().minusSeconds(20))

        when:
        replayJob.replay()

        then:
        1 * stripe.findActiveSubscriptionsByCustomerId(customerId) >> { throw new ApiConnectionException('offline') }
        !events.findById(eventId).processed
        !events.findById(eventId + '_update').processed
        currentTier().isBaseTier()

        when:
        replayJob.replay()

        then:
        events.findById(eventId).processed
        events.findById(eventId + '_update').processed
        currentTier().id == pro.id
    }

    def 'replay does not complete an event received after its selected receipt'() {
        given:
        savePending(eventId, 'customer.subscription.updated', Instant.now().minusSeconds(30))

        when:
        replayJob.replay()

        then:
        1 * stripe.findActiveSubscriptionsByCustomerId(customerId) >> {
            savePending(eventId + '_later', 'customer.subscription.updated', Instant.now())
            currentSubscriptions()
        }
        events.findById(eventId).processed
        !events.findById(eventId + '_later').processed
    }

    def 'unsupported webhook events are acknowledged without storage or replay'() {
        when:
        def response = deliver(eventId, 'invoice.payment_failed')

        then:
        response == HttpStatus.OK
        events.findById(eventId) == null

        when:
        replayJob.replay()

        then:
        0 * stripe.findActiveSubscriptionsByCustomerId(_)
    }

    def 'replay restores the Stripe subscription object from the saved payload'() {
        given:
        savePending(eventId, 'customer.subscription.updated', Instant.now())

        when:
        def metadata = io.github.blakedunaway.billing.model.StripeEventMetaData.from(events.findById(eventId))

        then:
        metadata.stripeObject instanceof Subscription
        metadata.stripeObject.id == 'sub_current'
        metadata.customerId == customerId
        metadata.eventId == eventId
    }

    def 'replay selection excludes processed receipts and receipts without a customer or payload'() {
        given:
        savePending(eventId, 'customer.subscription.updated', Instant.now())
        events.markProcessed(eventId)
        savePending(eventId + '_no_customer', 'customer.subscription.updated', Instant.now(), null)
        events.save(StripeEvent.builder().eventId(eventId + '_legacy').eventType('customer.subscription.updated')
                               .customerId(customerId).receivedAt(Instant.now()).build())

        expect:
        events.findPendingForReplay(handler.supportedEventTypes()).empty
    }

    def 'equal receipt times still select only one event per customer'() {
        given:
        def receivedAt = Instant.now()
        savePending(eventId, 'customer.subscription.created', receivedAt)
        savePending(eventId + '_update', 'customer.subscription.updated', receivedAt)

        when:
        replayJob.replay()

        then:
        1 * stripe.findActiveSubscriptionsByCustomerId(customerId) >> { currentSubscriptions() }
        events.findById(eventId).processed
        events.findById(eventId + '_update').processed
    }

    def 'replay completion commit failure rolls back the tier and entire backlog'() {
        given:
        savePending(eventId + '_older', 'customer.subscription.created', Instant.now().minusSeconds(30))
        savePending(eventId, 'customer.subscription.updated', Instant.now().minusSeconds(20))

        when:
        replayJob.replay()

        then:
        1 * events.markProcessed(eventId) >> { failCompletionCommit() }
        currentTier().isBaseTier()
        !events.findById(eventId).processed
        !events.findById(eventId + '_older').processed
        users.loadPlatformUserById(user.id).subscriptionSyncedAt == null
    }

    private void savePending(String id, String type, Instant receivedAt, String customer = customerId) {
        def snapshot = subscription('sub_current', pro, 200) + [customer: customer]
        def payload = new ObjectMapper().writeValueAsString([
                id: id, object: 'event', type: type, api_version: Stripe.API_VERSION, data: [object: snapshot]])
        events.save(StripeEvent.builder().eventId(id).eventType(type).customerId(customer)
                               .payload(payload).receivedAt(receivedAt).build())
    }

    private PlatformUserTier tier(String name, int price, String priceId, boolean baseTier = false) {
        def existing = tierRepository.findByTierPrice(price * 1000).orElse(null)
        def saved = tierRepository.saveAndFlush(new PlatformUserTierEntity(existing?.tierId, priceId, name, price * 1000,
                                                                           name, 100, 100, 100, 100, true, null, baseTier))
        tiers.findTierById(saved.tierId)
    }

    private PlatformUserTier currentTier() { users.loadPlatformUserById(user.id).tier }

    private void setLocalTier(PlatformUserTier tier) {
        user = users.savePlatformUser(PlatformUser.from(user).tier(tier).build())
    }

    private Map subscription(String id, PlatformUserTier tier, long created) {
        [id            : id, object: 'subscription', customer: customerId, status: 'active', created: created,
         latest_invoice: 'in_' + id, items: [object: 'list', data: [[id    : 'si_' + id,
                                                                     object: 'subscription_item', price: [id: tier.stripePriceId, object: 'price']]]]]
    }

    private List<Subscription> currentSubscriptions() {
        activeSubscriptions.collect {
            ApiResource.GSON.fromJson(new ObjectMapper().writeValueAsString(it), Subscription)
        }
    }

    private void addDuplicate() {
        activeSubscriptions = [subscription('sub_current', pro, 200), subscription('sub_old', premium, 100)]
    }

    private HttpStatus deliver(String id = eventId, String type = 'customer.subscription.updated', Map snapshot = null) {
        def payload = new ObjectMapper().writeValueAsString([
                id         : id,
                object     : 'event', type: type,
                api_version: Stripe.API_VERSION,
                data: [object: snapshot ?: subscription('sub_current', pro, 200)]])
        def timestamp = Instant.now().epochSecond
        def mac = Mac.getInstance('HmacSHA256')
        mac.init(new SecretKeySpec('test-stripe-webhook-secret'.bytes, 'HmacSHA256'))
        def signature = mac.doFinal("${timestamp}.${payload}".bytes).encodeHex()
        webhook.handleStripeEvent(payload, "t=${timestamp},v1=${signature}")
    }

    private boolean failCompletionCommit() {
        // Run the actual completion UPDATE, then fail at commit so the tier and event must both roll back.
        def repository = ReflectionTestUtils.getField(events, 'stripeEventRepository')
        boolean result = repository.markProcessed(eventId)
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {

            @Override
            void beforeCommit(boolean readOnly) {
                throw new DataAccessResourceFailureException()
            }
        })
        result
    }

}
