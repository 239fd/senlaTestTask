package by.senla.senlatest.client;

import by.senla.senlatest.config.BinanceProperties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withRawStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class BinanceClientTest {

    private static final String SYMBOL = "BTCUSDT";
    private static final Duration BACKOFF = Duration.ofMinutes(3);
    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final BinanceClient client = new BinanceClient(builder, new BinanceProperties(
            URI.create("https://binance.test"), "BNBUSDT", Duration.ofSeconds(30), BACKOFF, true));

    @AfterEach
    void verifyRequest() {
        server.verify();
    }

    @Test
    void fetchesTheRequestedSymbolWithoutLosingDecimalPrecision() {
        respondWith(withSuccess("""
                {"mins": 5, "price": "12345.123456789012345678", "closeTime": 1694061154503}
                """, MediaType.APPLICATION_JSON));

        BigDecimal price = client.getAveragePrice(SYMBOL);

        assertThat(price).isEqualByComparingTo("12345.123456789012345678");
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 418})
    void readsRetryAfterInSecondsForRateLimitsAndIpBans(int status) {
        respondWith(withRawStatus(status).header(HttpHeaders.RETRY_AFTER, "75"));

        Throwable error = catchThrowable(() -> client.getAveragePrice(SYMBOL));

        assertThat(error).isInstanceOfSatisfying(BinanceRateLimitException.class,
                ex -> assertThat(ex.getRetryAfter()).isEqualTo(Duration.ofSeconds(75)));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "invalid", "0", "-1"})
    void usesConfiguredBackoffWhenRetryAfterIsMissingOrInvalid(String retryAfter) {
        var response = withRawStatus(429);
        if (retryAfter != null) {
            response.header(HttpHeaders.RETRY_AFTER, retryAfter);
        }
        respondWith(response);

        Throwable error = catchThrowable(() -> client.getAveragePrice(SYMBOL));

        assertThat(error).isInstanceOfSatisfying(BinanceRateLimitException.class,
                ex -> assertThat(ex.getRetryAfter()).isEqualTo(BACKOFF));
    }

    @ParameterizedTest
    @ValueSource(ints = {400, 503})
    void preservesOtherHttpErrors(int status) {
        respondWith(withRawStatus(status));

        Throwable error = catchThrowable(() -> client.getAveragePrice(SYMBOL));

        assertThat(error).isInstanceOfSatisfying(RestClientResponseException.class,
                ex -> assertThat(ex.getStatusCode().value()).isEqualTo(status));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "{}", "{\"price\":\"invalid\"}", "{\"price\":\"0\"}", "{\"price\":\"-1\"}"})
    void rejectsResponsesWithoutAValidPrice(String body) {
        respondWith(withSuccess(body, MediaType.APPLICATION_JSON));

        Throwable error = catchThrowable(() -> client.getAveragePrice(SYMBOL));

        assertThat(error).isInstanceOf(RestClientException.class);
    }

    private void respondWith(ResponseCreator response) {
        server.expect(requestTo("https://binance.test/api/v3/avgPrice?symbol=" + SYMBOL))
                .andExpect(method(HttpMethod.GET))
                .andRespond(response);
    }
}
