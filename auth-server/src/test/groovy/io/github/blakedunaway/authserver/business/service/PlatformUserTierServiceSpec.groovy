package io.github.blakedunaway.authserver.business.service

import io.github.blakedunaway.authserver.TestSpec
import io.github.blakedunaway.authserver.business.model.user.PlatformUserTier
import io.github.blakedunaway.authserver.config.redis.RedisStore
import io.github.blakedunaway.authserver.integration.repository.jpa.PlatformUserTierJpaRepository
import io.github.blakedunaway.authserver.mapper.UserMapper
import io.github.blakedunaway.billing.model.PlatformUserTierState
import org.spockframework.spring.SpringBean
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.annotation.Propagation
import org.springframework.dao.DataIntegrityViolationException

@Import(PlatformUserTierService)
@Transactional
class PlatformUserTierServiceSpec extends TestSpec {
    @Autowired
    PlatformUserTierService tiers

    @Autowired
    PlatformUserTierJpaRepository repository

    @Autowired
    UserMapper mapper

    @SpringBean
    RedisStore redis = Mock()

    def setup() {
        if (repository.findByTierPrice(0).empty) {
            repository.saveAndFlush(mapper.platformUserTierToPlatformUserTierEntity(
                    PlatformUserTier.builder().name('Base').price(0).baseTier(true).build()))
        }
    }

    def 'tiers are returned in ascending price order'() {
        given:
        def expensive = create('Expensive', 300)
        def cheapest = create('Cheapest', 100)
        def middle = create('Middle', 200)
        def ids = [expensive.id, cheapest.id, middle.id]

        expect:
        tiers.findAllTiers().findAll { it.id in ids }*.price == [100, 200, 300]
    }

    def 'a new tier cannot reuse an existing price even when the existing tier is inactive'() {
        given:
        tiers.saveTier(PlatformUserTier.builder().name('Inactive').price(100).active(false).build())

        when:
        create('Duplicate', 100)

        then:
        def failure = thrown(IllegalArgumentException)
        failure.message.contains('already exists')
    }

    def 'editing a tier keeps its identity and permits its existing price'() {
        given:
        def tier = create('Original', 100)

        when:
        def saved = tiers.saveTier(tier.toBuilder().name('Renamed').build())

        then:
        saved.id == tier.id
        saved.price == 100
        saved.name == 'Renamed'
    }

    def 'editing to another tier price is rejected without changing either tier'() {
        given:
        def first = create('First', 100)
        def second = create('Second', 200)

        when:
        tiers.saveTier(first.toBuilder().price(200).build())

        then:
        thrown(IllegalArgumentException)
        repository.findById(first.id).orElseThrow().tierPrice == 100
        repository.findById(second.id).orElseThrow().tierPrice == 200
    }

    def 'the database prevents duplicate prices even when the service is bypassed'() {
        given:
        create('Existing', 100)

        when:
        repository.saveAndFlush(mapper.platformUserTierToPlatformUserTierEntity(
                PlatformUserTier.builder().name('Duplicate').price(100).build()))

        then:
        thrown(DataIntegrityViolationException)
    }

    def 'tier identity uses its id while upgrade and downgrade comparisons use price'() {
        given:
        def tier = create('Original', 100)
        def changedPrice = tier.toBuilder().price(200).build()
        def anotherTier = tier.toBuilder().id(UUID.randomUUID()).build()
        def state = new PlatformUserTierState(UUID.randomUUID(), tier.id)

        expect:
        tier.isSameTier(changedPrice)
        !tier.isSameTier(anotherTier)
        state.isOnTier(changedPrice)
        !state.isOnTier(anotherTier)
        changedPrice.isHigherThan(tier)
        tier.isLowerThan(changedPrice)
    }

    def 'base tier is selected by its flag independently of price'() {
        given:
        def zeroPrice = tiers.resolveStarterTier()
        def base = tiers.saveTier(PlatformUserTier.builder().name('Explicit base').price(100).baseTier(true).build())

        expect:
        tiers.resolveStarterTier().id == base.id
        base.isBaseTier()
        !tiers.findTierById(zeroPrice.id).isBaseTier()
        repository.findAll().count { it.baseTier } == 1
    }

    def 'the current base cannot be cleared without selecting a replacement'() {
        given:
        def base = tiers.resolveStarterTier()

        when:
        tiers.saveTier(base.toBuilder().baseTier(false).build())

        then:
        def failure = thrown(IllegalArgumentException)
        failure.message.contains('base tier is required')
        tiers.resolveStarterTier().id == base.id
    }

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    def 'a failed replacement rolls back removal of the old base flag'() {
        given:
        def original = tiers.resolveStarterTier()
        def occupiedProduct = tiers.saveTier(PlatformUserTier.builder().name('Product owner').price(201)
                .stripeProductId('prod_base_rollback_' + UUID.randomUUID()).build())

        when:
        tiers.saveTier(PlatformUserTier.builder().name('Failed base').price(202).baseTier(true)
                .stripeProductId(occupiedProduct.stripeProductId).build())

        then:
        thrown(DataIntegrityViolationException)
        tiers.resolveStarterTier().id == original.id
        repository.findAll().count { it.baseTier } == 1

        cleanup:
        repository.deleteById(occupiedProduct.id)
    }

    private PlatformUserTier create(String name, int price) {
        tiers.saveTier(PlatformUserTier.builder().name(name).price(price).build())
    }
}
