package io.github.blakedunaway.billing.service

import com.stripe.StripeClient
import com.stripe.exception.ApiConnectionException
import com.stripe.exception.InvalidRequestException
import com.stripe.model.Price
import com.stripe.model.PriceCollection
import com.stripe.model.Product
import com.stripe.model.ProductCollection
import com.stripe.model.Subscription
import com.stripe.model.SubscriptionCollection
import com.stripe.service.SubscriptionService
import com.stripe.service.PriceService
import com.stripe.service.ProductService
import com.stripe.service.V1Services
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier
import io.github.blakedunaway.authserver.business.service.PlatformUserTierService
import io.github.blakedunaway.authserver.business.service.UserService
import spock.lang.Specification

class StripeTierSynchronizationServiceSpec extends Specification {
    PlatformUserTierService tiers = Mock()
    StripeClient stripe = Mock()
    V1Services v1 = Mock()
    ProductService products = Mock()
    PriceService prices = Mock()
    StripeTierSynchronizationService service = new StripeTierSynchronizationService(tiers, stripe)

    def setup() {
        stripe.v1() >> v1
        v1.products() >> products
        v1.prices() >> prices
        products.list(_) >> Stub(ProductCollection) { autoPagingIterable() >> [] }
    }

    def 'linked tiers always update product details without replacing a matching price'() {
        given:
        def tier = tier('price_existing', 15)
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_existing') >> price('price_existing', tier)
        products.retrieve('prod_existing') >> product('prod_existing', 'price_existing', tier)

        when:
        service.synchronize()

        then:
        1 * products.update('prod_existing', { it.name == tier.name && it.description == tier.description &&
                it.defaultPrice == 'price_existing' })
        0 * products.create(_, _)
        0 * prices.update(_, _)
        0 * prices.create(_, _)
        0 * tiers.updateStripeReferences(_, _, _)
    }

    def 'existing product name and description are synchronized from the database'() {
        given:
        def tier = tier('price_existing', 15)
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_existing') >> price('price_existing', tier)
        products.retrieve('prod_existing') >> new Product(id: 'prod_existing', active: true, name: 'Old name',
                description: 'Old description', defaultPrice: 'price_existing')

        when:
        service.synchronize()

        then:
        1 * products.update('prod_existing', { it.name == tier.name && it.description == tier.description })
        0 * prices.create(_, _)
        0 * tiers.updateStripeReferences(_, _, _)
    }

    def 'an archived product and cleared description are reconciled with its database tier'() {
        given:
        def tier = PlatformUserTier.builder().id(UUID.randomUUID()).name('Example').price(15).stripePriceId('price_existing').stripeProductId('prod_existing').build()
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_existing') >> price('price_existing', tier)
        products.retrieve('prod_existing') >> new Product(id: 'prod_existing', active: false, name: tier.name,
                description: 'Removed description', defaultPrice: 'price_existing')

        when:
        service.synchronize()

        then:
        1 * products.update('prod_existing', { it.active && it.description == com.stripe.param.common.EmptyParam.EMPTY })
        0 * prices.create(_, _)
        0 * tiers.updateStripeReferences(_, _, _)
    }

    def 'changed database amount creates a new price and preserves the old price tier association'() {
        given:
        def tier = tier('price_old', 25)
        def oldPrice = price('price_old', tier)
        oldPrice.unitAmount = 1500L
        oldPrice.metadata = [:]
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_old') >> oldPrice
        products.retrieve('prod_existing') >> product('prod_existing', 'price_old', tier)
        prices.list(_) >> Stub(PriceCollection) { autoPagingIterable() >> [] }

        when:
        service.synchronize()

        then:
        1 * prices.update('price_old', { it.metadata.platformUserTierId == tier.id.toString() })
        1 * prices.create({ it.product == 'prod_existing' && it.unitAmount == 2500L && it.currency == 'usd' &&
                it.recurring.interval.value == 'month' && it.metadata.platformUserTierId == tier.id.toString() }, _) >>
                price('price_new', tier)
        1 * products.update('prod_existing', { it.defaultPrice == 'price_new' })
        1 * tiers.updateStripeReferences(tier.id, 'price_new', _)
    }

    def 'a previously created matching price is reused on retry'() {
        given:
        def tier = tier('price_old', 25)
        def oldPrice = price('price_old', tier)
        oldPrice.unitAmount = 1500L
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_old') >> oldPrice
        products.retrieve('prod_existing') >> product('prod_existing', 'price_new', tier)
        prices.list(_) >> Stub(PriceCollection) { autoPagingIterable() >> [price('price_new', tier)] }

        when:
        service.synchronize()

        then:
        0 * prices.create(_, _)
        1 * products.update('prod_existing', { it.defaultPrice == 'price_new' })
        1 * tiers.updateStripeReferences(tier.id, 'price_new', _)
    }

    def 'missing price ID creates a product and price from the database including the free tier'() {
        given:
        def tier = tier(missingPrice, dollars)
        tiers.findAllTiers() >> [tier]
        def productId = 'platform-tier-' + tier.id
        products.retrieve(productId) >> { throw missingProduct() }
        prices.retrieve('price_created') >> price('price_created', tier)

        when:
        service.synchronize()

        then:
        1 * products.create({ params ->
            params.id == productId && params.name == tier.name && params.description == tier.description &&
                    params.defaultPriceData.currency == 'usd' && params.defaultPriceData.unitAmount == dollars * 100L &&
                    params.defaultPriceData.recurring.interval.value == 'month'
        }, { it.idempotencyKey == 'create-' + productId }) >> product(productId, 'price_created', tier)
        1 * tiers.updateStripeReferences(tier.id, 'price_created', _)

        where:
        missingPrice | dollars
        null         | 15
        ''           | 0
        '  '         | 25
    }

    def 'database failure after product creation retrieves the same product on retry'() {
        given:
        def tier = tier(null, 15)
        def productId = 'platform-tier-' + tier.id
        def created = product(productId, 'price_created', tier)
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_created') >> price('price_created', tier)

        when:
        service.synchronize()

        then:
        1 * products.retrieve(productId) >> { throw missingProduct() }
        1 * products.create(_, _) >> created
        1 * tiers.updateStripeReferences(tier.id, 'price_created', _) >> { throw new IllegalStateException('Database unavailable') }
        thrown(IllegalStateException)

        when:
        service.synchronize()

        then:
        1 * products.retrieve(productId) >> created
        0 * products.create(_, _)
        1 * tiers.updateStripeReferences(tier.id, 'price_created', _)
    }

    def 'failure on one tier does not stop the next tier'() {
        given:
        def failed = tier(null, 15)
        def next = tier(null, 25)
        tiers.findAllTiers() >> [failed, next]
        prices.retrieve('price_next') >> price('price_next', next)

        when:
        service.synchronize()

        then:
        thrown(IllegalStateException)
        1 * products.retrieve('platform-tier-' + failed.id) >> { throw new ApiConnectionException('Stripe unavailable') }
        0 * tiers.updateStripeReferences(failed.id, _, _)
        1 * products.retrieve('platform-tier-' + next.id) >> product('platform-tier-' + next.id, 'price_next', next)
        1 * tiers.updateStripeReferences(next.id, 'price_next', _)
        0 * products.create(_, _)
    }

    def 'an invalid Stripe request is not mistaken for a missing product'() {
        given:
        tiers.findAllTiers() >> [tier(null, 15)]
        products.retrieve(_) >> { throw new InvalidRequestException('Invalid request', null, null, 'parameter_invalid', 400, null) }

        when:
        service.synchronize()

        then:
        thrown(IllegalStateException)
        0 * products.create(_, _)
        0 * tiers.updateStripeReferences(_, _, _)
    }

    def 'an older subscription price still resolves after the tier current price changes'() {
        given:
        def tier = tier('price_new', 25)
        def billing = new StripeService(stripe, Mock(StripeCustomerService), tiers, Mock(UserService), Mock(StripeEventClaimManager))
        tiers.resolvePlatformUserTier('price_old') >> null
        prices.retrieve('price_old') >> price('price_old', tier)
        tiers.findTierById(tier.id) >> tier

        when:
        def resolved = billing.resolvePlatformUserTier('price_old')

        then:
        resolved.is(tier)
    }

    def 'inactive database tiers archive their Stripe product without losing the price association'() {
        given:
        def tier = tier('price_existing', 15).toBuilder().active(false).build()
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_existing') >> price('price_existing', tier)
        products.retrieve('prod_existing') >> product('prod_existing', 'price_existing', tier)

        when:
        service.synchronize()

        then:
        1 * products.update('prod_existing', { !it.active && it.defaultPrice == 'price_existing' })
        0 * tiers.saveTier(_)
    }

    def 'activating a tier also reactivates its archived Stripe price'() {
        given:
        def tier = tier('price_archived', 15)
        def archivedPrice = price('price_archived', tier)
        archivedPrice.active = false
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_archived') >> archivedPrice
        products.retrieve('prod_existing') >> product('prod_existing', 'price_archived', tier)

        when:
        service.synchronize()

        then:
        1 * prices.update('price_archived', { it.active })
        1 * products.update('prod_existing', { it.active })
    }

    def 'unknown active and archived products import as inactive zero-limit tiers'() {
        given:
        def existing = tier('price_existing', 15)
        tiers.findAllTiers() >> [existing]
        prices.retrieve('price_existing') >> price('price_existing', existing)
        products.retrieve('prod_existing') >> product('prod_existing', 'price_existing', existing)
        def activeProduct = new Product(id: 'prod_new', name: 'New', active: true, defaultPrice: 'price_new', metadata: [:])
        def archivedProduct = new Product(id: 'prod_archived', name: 'Archived', active: false, defaultPrice: 'price_archived', metadata: [:])
        def newPrice = price('price_new', existing)
        newPrice.unitAmount = 3000L
        def archivedPrice = price('price_archived', existing)
        archivedPrice.unitAmount = 4000L
        prices.retrieve('price_new') >> newPrice
        prices.retrieve('price_archived') >> archivedPrice

        when:
        service.synchronize()

        then:
        1 * products.list({ it.active == null && it.limit == 100L }) >> Stub(ProductCollection) {
            autoPagingIterable() >> [product('prod_existing', 'price_existing', existing), activeProduct, archivedProduct]
        }
        1 * tiers.saveTier({ it.stripeProductId == 'prod_new' && it.stripePriceId == 'price_new' && !it.active &&
            it.price == 30 && it.allowedNumberOfRegisteredClients == 0 &&
            it.allowedNumberOfGlobalUsers == 0 && it.allowedNumberOfGlobalScopes == 0 && it.allowedNumberOfGlobalAuthorities == 0 })
        1 * tiers.saveTier({ it.stripeProductId == 'prod_archived' && !it.active })
        0 * products.update('prod_new', _)
        0 * products.update('prod_archived', _)
    }

    def 'importing the same product again updates its existing tier instead of creating a duplicate'() {
        given:
        List<PlatformUserTier> catalog = []
        tiers.findAllTiers() >> { catalog.toList() }
        def importedProduct = new Product(id: 'prod_new', name: 'New', active: true, defaultPrice: 'price_new', metadata: [:])
        def importedPrice = price('price_new', tier('price_new', 15))
        importedPrice.product = 'prod_new'
        importedPrice.metadata = [:]
        prices.retrieve('price_new') >> importedPrice
        products.retrieve('prod_new') >> importedProduct

        when:
        service.synchronize()
        service.synchronize()

        then:
        2 * products.list(_) >> Stub(ProductCollection) { autoPagingIterable() >> [importedProduct] }
        1 * tiers.saveTier(_) >> { PlatformUserTier saved ->
            catalog.add(saved.toBuilder().id(UUID.randomUUID()).build())
            catalog.last()
        }
        catalog.size() == 1
        !catalog.first().active
        1 * products.update('prod_new', { !it.active })
    }


    def 'an imported product with an occupied price is reported without creating another tier'() {
        given:
        tiers.findAllTiers() >> []
        def product = new Product(id: 'prod_duplicate', name: 'Duplicate', active: true, defaultPrice: 'price_duplicate')
        prices.retrieve('price_duplicate') >> price('price_duplicate', tier('price_duplicate', 15))

        when:
        service.synchronize()

        then:
        1 * products.list(_) >> Stub(ProductCollection) { autoPagingIterable() >> [product] }
        1 * tiers.saveTier(_) >> { throw new IllegalArgumentException('A tier with this price already exists.') }
        thrown(IllegalStateException)
    }

    def 'base eligibility checks active subscriptions on current and archived prices'() {
        given:
        def remoteSubscriptions = Mock(SubscriptionService)
        v1.subscriptions() >> remoteSubscriptions
        def billing = new StripeService(stripe, Mock(StripeCustomerService), tiers, Mock(UserService), Mock(StripeEventClaimManager))
        def tier = tier('price_current', 15)
        def archived = price('price_old', tier)
        archived.active = false

        when:
        def occupied = billing.hasActiveSubscriptionsForTier(tier)

        then:
        1 * prices.list({ it.product == 'prod_existing' && it.active == null }) >> Stub(PriceCollection) {
            autoPagingIterable() >> [price('price_current', tier), archived]
        }
        1 * remoteSubscriptions.list({ it.price == 'price_current' && it.status.value == 'active' && it.limit == 1L }) >>
                new SubscriptionCollection(data: [])
        1 * remoteSubscriptions.list({ it.price == 'price_old' && it.status.value == 'active' }) >>
                new SubscriptionCollection(data: [new Subscription(id: 'sub_old_price')])
        occupied
    }

    def 'tiers without subscriptions are eligible to become the base'() {
        given:
        def remoteSubscriptions = Mock(SubscriptionService)
        v1.subscriptions() >> remoteSubscriptions
        def billing = new StripeService(stripe, Mock(StripeCustomerService), tiers, Mock(UserService), Mock(StripeEventClaimManager))
        def tier = tier('price_current', 15)

        when:
        def occupied = billing.hasActiveSubscriptionsForTier(tier)

        then:
        1 * prices.list(_) >> Stub(PriceCollection) { autoPagingIterable() >> [price('price_current', tier)] }
        1 * remoteSubscriptions.list(_) >> new SubscriptionCollection(data: [])
        !occupied
    }

    def 'unsynchronized new tiers do not need a Stripe subscription lookup'() {
        given:
        def billing = new StripeService(stripe, Mock(StripeCustomerService), tiers, Mock(UserService), Mock(StripeEventClaimManager))

        expect:
        !billing.hasActiveSubscriptionsForTier(tier(null, 15))
    }

    private PlatformUserTier tier(String priceId, int dollars) {
        PlatformUserTier.builder().id(UUID.randomUUID()).name('Example').description('Database description')
                .price(dollars).stripePriceId(priceId).stripeProductId(priceId?.trim() ? 'prod_existing' : null).build()
    }

    private Price price(String id, PlatformUserTier tier) {
        new Price(id: id, product: 'prod_existing', active: true, currency: 'usd', unitAmount: tier.price * 100L,
                recurring: new Price.Recurring(interval: 'month', intervalCount: 1L),
                metadata: [platformUserTierId: tier.id.toString()])
    }

    private Product product(String id, String priceId, PlatformUserTier tier) {
        new Product(id: id, active: true, name: tier.name, description: tier.description, defaultPrice: priceId)
    }

    private InvalidRequestException missingProduct() {
        new InvalidRequestException('No such product', 'id', null, 'resource_missing', 404, null)
    }
}
