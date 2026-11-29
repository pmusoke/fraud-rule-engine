package com.fraudengine.fraudruleengine.deserializer;

import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

public class StrictLongDeserializer
        extends ValueDeserializer<Long> {

    @Override
    public Long deserialize(
            JsonParser parser,
            DeserializationContext context) {

        if (parser.currentToken() != JsonToken.VALUE_NUMBER_INT) {
            return context.reportInputMismatch(
                    Long.class,
                    "Value must be a whole JSON number"
            );
        }

        return parser.getLongValue();
    }
}