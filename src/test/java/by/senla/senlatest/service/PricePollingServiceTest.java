package by.senla.senlatest.service;

import by.senla.senlatest.client.BinanceClient;
import by.senla.senlatest.client.BinanceRateLimitException;
import by.senla.senlatest.config.BinanceProperties;
import by.senla.senlatest.config.PollingConfiguration;
import by.senla.senlatest.repository.PriceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.retry.backoff.NoBackOffPolicy;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;

class PricePollingServiceTest {

    private static final String SYMBOL = "BNBUSDT";
    private static final Instant START = Instant.parse("2026-09-01T00:00:00Z");
    private static final BigDecimal PRICE = new BigDecimal("612.12345678");

    private final BinanceClient client = mock(BinanceClient.class);
    private final PriceRepository repository = mock(PriceRepository.class);
    private final Clock clock = mock(Clock.class);
    private final BinanceProperties properties = new BinanceProperties(
            URI.create("https://binance.test"), SYMBOL, Duration.ofSeconds(30), Duration.ofMinutes(2), true);
    private PricePollingService service;

    @BeforeEach
    void setUp() {
        var retries = new PollingConfiguration().pollingRetryTemplate();
        retries.setBackOffPolicy(new NoBackOffPolicy());
        service = new PricePollingServiceImpl(client, repository, properties, clock, retries);
    }

    @Test
    void savesTheTimeOfReceiptToWholeSeconds() {
        given(clock.instant()).willReturn(START, START.plusSeconds(2).plusNanos(987_654_321));
        given(client.getAveragePrice(SYMBOL)).willReturn(PRICE);

        service.fetchAndSavePrice();

        then(repository).should().insertIfAbsent(SYMBOL, PRICE, START.plusSeconds(2));
    }

    @Test
    void retriesTemporaryFailuresWithinTheSamePoll() {
        given(client.getAveragePrice(SYMBOL))
                .willThrow(new ResourceAccessException("Timeout"))
                .willThrow(new HttpServerErrorException(HttpStatus.SERVICE_UNAVAILABLE))
                .willReturn(PRICE);

        pollAt(START);

        then(client).should(times(3)).getAveragePrice(SYMBOL);
        then(repository).should().insertIfAbsent(SYMBOL, PRICE, START);
        then(repository).shouldHaveNoMoreInteractions();
    }

    @Test
    void stopsAfterThreeFailedRequestsAndResumesOnTheNextPoll() {
        var timeout = new ResourceAccessException("Timeout");
        given(client.getAveragePrice(SYMBOL)).willThrow(timeout, timeout, timeout).willReturn(PRICE);

        pollAt(START);
        pollAt(START.plusSeconds(30));

        then(client).should(times(4)).getAveragePrice(SYMBOL);
        then(repository).should().insertIfAbsent(SYMBOL, PRICE, START.plusSeconds(30));
        then(repository).shouldHaveNoMoreInteractions();
    }

    @Test
    void clientErrorIsNotRetriedAndTheNextPollSucceeds() {
        given(client.getAveragePrice(SYMBOL))
                .willThrow(new HttpClientErrorException(HttpStatus.BAD_REQUEST))
                .willReturn(PRICE);

        pollAt(START);
        pollAt(START.plusSeconds(30));

        then(repository).should().insertIfAbsent(SYMBOL, PRICE, START.plusSeconds(30));
        then(repository).shouldHaveNoMoreInteractions();
    }

    @ParameterizedTest
    @ValueSource(strings = {"100000000000000000000", "0.0000000000000000001"})
    void priceOutsideColumnPrecisionDoesNotBlockLaterPolls(String invalidPrice) {
        given(client.getAveragePrice(SYMBOL)).willReturn(new BigDecimal(invalidPrice), PRICE);

        pollAt(START);
        pollAt(START.plusSeconds(30));

        then(repository).should().insertIfAbsent(SYMBOL, PRICE, START.plusSeconds(30));
        then(repository).shouldHaveNoMoreInteractions();
    }

    @ParameterizedTest
    @ValueSource(ints = {429, 418})
    void skipsRequestsUntilRetryAfterExpires(int status) {
        given(client.getAveragePrice(SYMBOL))
                .willThrow(new BinanceRateLimitException(status, Duration.ofSeconds(60)))
                .willReturn(PRICE);

        pollAt(START);
        pollAt(START.plusSeconds(30));
        pollAt(START.plusSeconds(60));

        then(client).should(times(2)).getAveragePrice(SYMBOL);
        then(repository).should().insertIfAbsent(SYMBOL, PRICE, START.plusSeconds(60));
        then(repository).shouldHaveNoMoreInteractions();
    }

    @Test
    void retriesTheInsertWithoutRequestingAnotherPrice() {
        given(client.getAveragePrice(SYMBOL)).willReturn(PRICE);
        given(repository.insertIfAbsent(SYMBOL, PRICE, START))
                .willThrow(new DataAccessResourceFailureException("Connection lost"))
                .willReturn(1);

        pollAt(START);

        then(client).should().getAveragePrice(SYMBOL);
        then(repository).should(times(2)).insertIfAbsent(SYMBOL, PRICE, START);
    }

    @Test
    void retriesPendingObservationAfterDatabaseRecoversBeforeFetchingAnotherPrice() {
        Instant nextPoll = START.plusSeconds(30);
        given(client.getAveragePrice(SYMBOL)).willReturn(PRICE, BigDecimal.TEN);
        var failure = new DataAccessResourceFailureException("Connection lost");
        given(repository.insertIfAbsent(SYMBOL, PRICE, START)).willThrow(failure, failure, failure).willReturn(0);

        pollAt(START);
        pollAt(nextPoll);

        var order = inOrder(client, repository);
        then(client).should(order).getAveragePrice(SYMBOL);
        then(repository).should(order, times(4)).insertIfAbsent(SYMBOL, PRICE, START);
        then(client).should(order).getAveragePrice(SYMBOL);
        then(repository).should(order).insertIfAbsent(SYMBOL, BigDecimal.TEN, nextPoll);
        order.verifyNoMoreInteractions();
    }

    private void pollAt(Instant time) {
        given(clock.instant()).willReturn(time);
        service.fetchAndSavePrice();
    }
}
