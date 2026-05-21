package io.github.blakedunaway.billing.model;

import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

import java.util.UUID;

@Getter
@Builder
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class StripeCustomer {

    private final UUID platformUserId;

    private final String stripeCustomerId;

}
