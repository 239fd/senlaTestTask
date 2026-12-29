package by.senla.senlatest.service;

import by.senla.senlatest.client.BinanceClient;
import by.senla.senlatest.client.BinanceRateLimitException;
import by.senla.senlatest.config.BinanceProperties;
import by.senla.senlatest.entity.Price;
import by.senla.senlatest.repository.PriceRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.web.client.RestClientException;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class PricePollingServiceImpl implements PricePollingService {

    private final BinanceClient client;
    private final PriceRepository repository;
    private final BinanceProperties properties;
    private final Clock clock;
    private final RetryTemplate retryTemplate;

    private Instant blockedUntil = Instant.MIN;
    private PendingPrice pendingPrice;

    @Override
    public void fetchAndSavePrice() {
        String symbol = properties.symbol();
        try {
            if (pendingPrice != null) {
                savePendingPrice();
            }
            if (clock.instant().isBefore(blockedUntil)) {
                return;
            }

            log.info("Requesting average price from Binance for {}", symbol);
            BigDecimal price = withRetries("Binance request", () -> client.getAveragePrice(symbol));
            Instant fetchedAt = clock.instant().truncatedTo(ChronoUnit.SECONDS);
            log.info("Received average price from Binance for {}: price={}, fetchedAt={}", symbol, price, fetchedAt);

            if (!fitsPriceColumn(price)) {
                log.warn("Cannot store price {} for {} without loss of precision", price, symbol);
                return;
            }
            pendingPrice = new PendingPrice(price, fetchedAt);
            savePendingPrice();
        } catch (BinanceRateLimitException e) {
            blockedUntil = clock.instant().plus(e.getRetryAfter());
            log.warn("{} for {}. Polling paused until {}", e.getMessage(), symbol, blockedUntil);
        } catch (RestClientException e) {
            log.warn("Failed to fetch average price for {}. {}", symbol, e.getMessage());
        } catch (DataAccessException | TransactionException e) {
            log.error("Failed to save price for {}. Will retry on the next poll", symbol, e);
        }
    }

    private void savePendingPrice() {
        int inserted = withRetries("price insert", () ->
                repository.insertIfAbsent(properties.symbol(), pendingPrice.price(), pendingPrice.fetchedAt()));
        log.debug("{} price for {} at {}", inserted == 1 ? "Saved" : "Already stored",
                properties.symbol(), pendingPrice.fetchedAt());
        pendingPrice = null;
    }

    private <T> T withRetries(String operation, Supplier<T> action) {
        return retryTemplate.execute(context -> {
            if (context.getRetryCount() > 0) {
                log.warn("Retrying {} for {} after {}", operation, properties.symbol(),
                        context.getLastThrowable().getClass().getSimpleName());
            }
            return action.get();
        });
    }

    private boolean fitsPriceColumn(BigDecimal price) {
        BigDecimal normalized = price.stripTrailingZeros();
        long integerDigits = (long) normalized.precision() - normalized.scale();
        return integerDigits <= Price.PRECISION - Price.SCALE && normalized.scale() <= Price.SCALE;
    }

    private record PendingPrice(BigDecimal price, Instant fetchedAt) {
    }
}
