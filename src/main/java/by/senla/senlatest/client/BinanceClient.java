package by.senla.senlatest.client;

import by.senla.senlatest.config.BinanceProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Duration;

@Component
public class BinanceClient {

    private static final int IP_BANNED_STATUS = 418;

    private final RestClient restClient;
    private final Duration rateLimitBackoff;

    public BinanceClient(RestClient.Builder builder, BinanceProperties properties) {
        this.restClient = builder.baseUrl(properties.baseUrl()).build();
        this.rateLimitBackoff = properties.rateLimitBackoff();
    }

    public BigDecimal getAveragePrice(String symbol) {
        AveragePriceResponse body = restClient.get()
                .uri("/api/v3/avgPrice?symbol={symbol}", symbol)
                .retrieve()
                .onStatus(status -> status.value() == HttpStatus.TOO_MANY_REQUESTS.value()
                                || status.value() == IP_BANNED_STATUS,
                        (request, response) -> {
                            String header = response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER);
                            throw new BinanceRateLimitException(response.getStatusCode().value(), retryAfter(header));
                        })
                .body(AveragePriceResponse.class);

        if (body == null || body.price() == null || body.price().signum() <= 0) {
            throw new RestClientException("Missing or non-positive average price for " + symbol);
        }
        return body.price();
    }

    private Duration retryAfter(String header) {
        if (header == null) {
            return rateLimitBackoff;
        }
        try {
            int seconds = Integer.parseInt(header.trim());
            return seconds > 0 ? Duration.ofSeconds(seconds) : rateLimitBackoff;
        } catch (NumberFormatException e) {
            return rateLimitBackoff;
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record AveragePriceResponse(BigDecimal price) {
    }
}
