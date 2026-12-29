package by.senla.senlatest.client;

import lombok.Getter;
import org.springframework.web.client.RestClientException;

import java.time.Duration;

@Getter
public class BinanceRateLimitException extends RestClientException {

    private final Duration retryAfter;

    public BinanceRateLimitException(int statusCode, Duration retryAfter) {
        super("Binance returned HTTP " + statusCode);
        this.retryAfter = retryAfter;
    }
}
