package io.github.blakedunaway.billing.service

import com.stripe.StripeClient
import com.stripe.exception.ApiConnectionException
import com.stripe.exception.InvalidRequestException
import com.stripe.model.Price
import com.stripe.model.PriceCollection
import com.stripe.model.Product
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
        0 * tiers.updateStripePriceId(_, _)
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
        0 * tiers.updateStripePriceId(_, _)
    }

    def 'an archived product and cleared description are reconciled with its database tier'() {
        given:
        def tier = PlatformUserTier.builder().id(UUID.randomUUID()).name('Example').price(15).stripePriceId('price_existing').build()
        tiers.findAllTiers() >> [tier]
        prices.retrieve('price_existing') >> price('price_existing', tier)
        products.retrieve('prod_existing') >> new Product(id: 'prod_existing', active: false, name: tier.name,
                description: 'Removed description', defaultPrice: 'price_existing')

        when:
        service.synchronize()

        then:
        1 * products.update('prod_existing', { it.active && it.description == com.stripe.param.common.EmptyParam.EMPTY })
        0 * prices.create(_, _)
        0 * tiers.updateStripePriceId(_, _)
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
        1 * tiers.updateStripePriceId(tier.id, 'price_new')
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
        1 * tiers.updateStripePriceId(tier.id, 'price_new')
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
        1 * tiers.updateStripePriceId(tier.id, 'price_created')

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
        1 * tiers.updateStripePriceId(tier.id, 'price_created') >> { throw new IllegalStateException('Database unavailable') }
        thrown(IllegalStateException)

        when:
        service.synchronize()

        then:
        1 * products.retrieve(productId) >> created
        0 * products.create(_, _)
        1 * tiers.updateStripePriceId(tier.id, 'price_created')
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
        0 * tiers.updateStripePriceId(failed.id, _)
        1 * products.retrieve('platform-tier-' + next.id) >> product('platform-tier-' + next.id, 'price_next', next)
        1 * tiers.updateStripePriceId(next.id, 'price_next')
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
        0 * tiers.updateStripePriceId(_, _)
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

    private PlatformUserTier tier(String priceId, int dollars) {
        PlatformUserTier.builder().id(UUID.randomUUID()).name('Example').description('Database description')
                .price(dollars).stripePriceId(priceId).build()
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
