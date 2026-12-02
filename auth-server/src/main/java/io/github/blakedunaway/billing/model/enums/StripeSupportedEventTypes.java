package io.github.blakedunaway.billing.model.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@AllArgsConstructor
@Getter
public enum StripeSupportedEventTypes {

    SUBSCRIPTION(List.of("customer.subscription.updated", "customer.subscription.created", "customer.subscription.deleted"));

    private final List<String> eventNames;


}
