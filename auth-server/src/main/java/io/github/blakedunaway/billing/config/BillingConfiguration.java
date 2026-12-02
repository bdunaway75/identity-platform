package io.github.blakedunaway.billing.config;

import com.stripe.StripeClient;
import io.github.blakedunaway.billing.integration.entity.StripeCustomerEntity;
import io.github.blakedunaway.billing.integration.entity.StripeEventEntity;
import io.github.blakedunaway.billing.integration.repository.jpa.StripeCustomerJpaRepository;
import io.github.blakedunaway.billing.integration.repository.jpa.StripeEventJpaRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration
@EnableScheduling
@EntityScan(basePackageClasses = {StripeCustomerEntity.class, StripeEventEntity.class})
@EnableJpaRepositories(basePackageClasses = {StripeCustomerJpaRepository.class, StripeEventJpaRepository.class})
public class BillingConfiguration {

    @Bean
    StripeClient stripeClient(@Value("${stripe.secret-key}") final String secretKey) {
        return StripeClient.builder().setApiKey(secretKey).build();
    }

}
