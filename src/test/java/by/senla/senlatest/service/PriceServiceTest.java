package by.senla.senlatest.service;

import by.senla.senlatest.config.BinanceProperties;
import by.senla.senlatest.dto.TrendResponse;
import by.senla.senlatest.entity.Price;
import by.senla.senlatest.exception.InsufficientPriceDataException;
import by.senla.senlatest.exception.InvalidPriceQueryException;
import by.senla.senlatest.exception.PriceNotFoundException;
import by.senla.senlatest.mapper.PriceMapper;
import by.senla.senlatest.model.PricePeriod;
import by.senla.senlatest.model.Trend;
import by.senla.senlatest.repository.PriceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

class PriceServiceTest {

    private static final String SYMBOL = "BTCUSDT";
    private static final Instant FROM = Instant.parse("2026-09-01T23:59:59Z");
    private static final Instant TO = Instant.parse("2026-09-30T00:00:01Z");
    private static final PricePeriod PERIOD = new PricePeriod(FROM, TO);

    private final PriceRepository repository = mock(PriceRepository.class);
    private final BinanceProperties properties = new BinanceProperties(
            URI.create("https://binance.test"), SYMBOL, Duration.ofSeconds(30), Duration.ofMinutes(2), true);
    private final PriceService service = new PriceServiceImpl(repository, properties, new PriceMapper());

    @ParameterizedTest
    @CsvSource({
            "1.000000000000000001, 1.000000000000000002, UPWARD",
            "1.000000000000000002, 1.000000000000000001, DOWNWARD",
            "1.0, 1.00, FLAT"
    })
    void trendComparesExactPricesAndUsesRequestedUtcDates(BigDecimal first, BigDecimal last, Trend expected) {
        List<Price> observations = List.of(price(first), price(last));
        given(repository.findFirstAndLast(SYMBOL, FROM, TO)).willReturn(observations);

        TrendResponse result = service.getTrend(PERIOD);

        assertThat(result).isEqualTo(new TrendResponse(
                SYMBOL, LocalDate.of(2026, 9, 1), LocalDate.of(2026, 9, 30), expected));
    }

    @Test
    void trendReportsNoPricesForAnEmptyInterval() {
        given(repository.findFirstAndLast(SYMBOL, FROM, TO)).willReturn(List.of());

        Throwable error = catchThrowable(() -> service.getTrend(PERIOD));

        assertThat(error).isInstanceOf(PriceNotFoundException.class);
    }

    @Test
    void aSingleObservationCannotEstablishATrend() {
        Price observation = price(BigDecimal.TEN);
        given(repository.findFirstAndLast(SYMBOL, FROM, TO)).willReturn(List.of(observation));

        Throwable error = catchThrowable(() -> service.getTrend(PERIOD));

        assertThat(error).isInstanceOf(InsufficientPriceDataException.class);
    }

    @Test
    void averageAcceptsEqualBoundsAndPreservesPrecision() {
        BigDecimal price = new BigDecimal("98765.123456789012345678");
        given(repository.findAveragePrice(SYMBOL, FROM, FROM)).willReturn(Optional.of(price));

        var result = service.getAveragePrice(new PricePeriod(FROM, FROM));

        assertThat(result.averagePrice()).isEqualByComparingTo(price);
    }

    @Test
    void pageThatWouldOverflowIsRejectedBeforeQueryingTheDatabase() {
        int page = Integer.MAX_VALUE;

        Throwable error = catchThrowable(() -> service.getPrices(PERIOD, page, 1));

        assertThat(error).isInstanceOf(InvalidPriceQueryException.class);
        then(repository).shouldHaveNoInteractions();
    }

    private Price price(BigDecimal value) {
        Price price = mock(Price.class);
        given(price.getPrice()).willReturn(value);
        return price;
    }
}
