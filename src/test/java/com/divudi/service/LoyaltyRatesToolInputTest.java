package com.divudi.service;

import java.io.StringReader;
import java.math.BigDecimal;
import javax.json.Json;
import javax.json.JsonObject;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

// The AI Chat tool must send the loyalty rate exactly as given: 0 removes a rate.
class LoyaltyRatesToolInputTest {

    private static JsonObject text(String rate) {
        return Json.createObjectBuilder().add("ratePercent", rate).build();
    }

    @Test
    void tinyValueStaysTinyInTheRequestBody() {
        BigDecimal tiny = new BigDecimal("1e-400");
        for (JsonObject input : new JsonObject[]{text("1e-400"),
            Json.createObjectBuilder().add("ratePercent", tiny).build()}) {
            BigDecimal rate = AnthropicApiService.exactRatePercent(input);
            assertEquals(0, tiny.compareTo(rate));
            String body = Json.createObjectBuilder().add("ratePercent", rate).build().toString();
            JsonObject sent = Json.createReader(new StringReader(body)).readObject();
            assertEquals(0, tiny.compareTo(sent.getJsonNumber("ratePercent").bigDecimalValue()), body);
        }
    }

    @Test
    void zeroIsSentAsZero() {
        assertEquals(0, AnthropicApiService.exactRatePercent(text(" 0 ")).signum());
    }

    @Test
    void missingOrNonNumericRateIsRefused() {
        assertThrows(IllegalArgumentException.class,
                () -> AnthropicApiService.exactRatePercent(Json.createObjectBuilder().build()));
        assertThrows(IllegalArgumentException.class, () -> AnthropicApiService.exactRatePercent(text(" ")));
        assertThrows(IllegalArgumentException.class, () -> AnthropicApiService.exactRatePercent(text("NaN")));
        assertThrows(IllegalArgumentException.class, () -> AnthropicApiService.exactRatePercent(text("abc")));
    }
}
