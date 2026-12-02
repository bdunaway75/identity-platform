package io.github.blakedunaway.billing.model;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.StripeObject;
import com.stripe.net.ApiResource;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Objects;

@Getter
@RequiredArgsConstructor(access = AccessLevel.PRIVATE)
public class StripeEventMetaData {

    private final String eventId;

    private final String objectId;

    private final String customerId;

    private final StripeObject stripeObject;

    private final String eventType;

    public static StripeEventMetaData from(final Event event) throws EventDataObjectDeserializationException {
        final EventDataObjectDeserializer deserializer = event.getDataObjectDeserializer();
        final StripeObject object = deserializer.deserializeUnsafe();
        final JsonObject objectJson = JsonParser.parseString(deserializer.getRawJson()).getAsJsonObject();
        return new StripeEventMetaData(Objects.requireNonNull(event.getId(), "eventId"),
                                       objectJson.get("id").getAsString(), resolveCustomerId(event), object, event.getType());
    }

    public static StripeEventMetaData from(final StripeEvent event) throws EventDataObjectDeserializationException {
        return from(ApiResource.GSON.fromJson(event.getPayload(), Event.class));
    }

    public static String resolveCustomerId(final Event event) {
        final JsonObject objectJson = JsonParser.parseString(event.getDataObjectDeserializer().getRawJson()).getAsJsonObject();
        final var customer = objectJson.get("customer");
        return customer == null || customer.isJsonNull() ? null
                                  : customer.isJsonObject() ? customer.getAsJsonObject().get("id").getAsString()
                                  : customer.getAsString();
    }

}
