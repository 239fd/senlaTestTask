package by.senla.senlatest;

import by.senla.senlatest.entity.Price;
import by.senla.senlatest.repository.PriceRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "binance.polling-enabled=false")
@Import(TestcontainersConfiguration.class)
@Transactional
class PriceRepositoryTest {

    private static final String SYMBOL = "BNBUSDT";
    private static final Instant FROM = Instant.parse("2026-09-01T00:00:00Z");
    private static final Instant MIDDLE = FROM.plusSeconds(30);
    private static final Instant TO = FROM.plusSeconds(60);

    @Autowired
    private PriceRepository repository;

    @Test
    void duplicateDoesNotOverwriteTheOriginalPrice() {
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, FROM);

        int inserted = repository.insertIfAbsent(SYMBOL, BigDecimal.TEN, FROM);
        Price original = repository.findFirstBySymbolOrderByFetchedAtDesc(SYMBOL).orElseThrow();

        assertThat(inserted).isZero();
        assertThat(original.getPrice()).isEqualByComparingTo(BigDecimal.ONE);
    }

    @Test
    void samePriceCanBeRecordedAtAnotherTimeOrForAnotherSymbol() {
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, FROM);

        int laterObservation = repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, MIDDLE);
        int otherSymbol = repository.insertIfAbsent("BTCUSDT", BigDecimal.ONE, FROM);

        assertThat(laterObservation).isOne();
        assertThat(otherSymbol).isOne();
    }

    @Test
    void latestUsesFetchTimeWithinTheRequestedSymbol() {
        repository.insertIfAbsent(SYMBOL, BigDecimal.TEN, MIDDLE);
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, FROM);
        repository.insertIfAbsent("BTCUSDT", BigDecimal.ONE, TO);

        Price latest = repository.findFirstBySymbolOrderByFetchedAtDesc(SYMBOL).orElseThrow();

        assertThat(latest.getId()).isNotNull();
        assertThat(latest.getSymbol()).isEqualTo(SYMBOL);
        assertThat(latest.getFetchedAt()).isEqualTo(MIDDLE);
        assertThat(latest.getPrice()).isEqualByComparingTo(BigDecimal.TEN);
    }

    @Test
    void averageIncludesBothBoundsAndPreservesDecimalPrecision() {
        repository.insertIfAbsent(SYMBOL, new BigDecimal("10.000000000000000001"), FROM);
        repository.insertIfAbsent(SYMBOL, new BigDecimal("10.000000000000000008"), MIDDLE);
        repository.insertIfAbsent(SYMBOL, new BigDecimal("10.000000000000000003"), TO);
        repository.insertIfAbsent("BTCUSDT", BigDecimal.ONE, MIDDLE);
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, TO.plusSeconds(1));

        BigDecimal average = repository.findAveragePrice(SYMBOL, FROM, TO).orElseThrow();

        assertThat(average).isEqualByComparingTo("10.000000000000000004");
    }

    @Test
    void historyReturnsNewestFirstWithCorrectPageMetadata() {
        insertHistory();

        var first = repository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(
                SYMBOL, FROM, TO, PageRequest.of(0, 2));
        var last = repository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(
                SYMBOL, FROM, TO, PageRequest.of(1, 2));

        assertThat(first.getContent()).extracting(Price::getFetchedAt).containsExactly(TO, MIDDLE);
        assertThat(first.getTotalElements()).isEqualTo(3);
        assertThat(first.hasNext()).isTrue();
        assertThat(last.getContent()).extracting(Price::getFetchedAt).containsExactly(FROM);
        assertThat(last.hasNext()).isFalse();
    }

    @Test
    void trendUsesOnlyTheFirstAndLastObservationsInTheInterval() {
        insertHistory();

        var bounds = repository.findFirstAndLast(SYMBOL, FROM, TO);

        assertThat(bounds).extracting(Price::getSymbol).containsOnly(SYMBOL);
        assertThat(bounds).extracting(Price::getFetchedAt).containsExactly(FROM, TO);
    }

    @Test
    void trendReturnsASingleObservationOnlyOnce() {
        insertHistory();

        var bounds = repository.findFirstAndLast(SYMBOL, MIDDLE, MIDDLE);

        assertThat(bounds).extracting(Price::getFetchedAt).containsExactly(MIDDLE);
    }

    @Test
    void symbolWithoutHistoryReturnsNoValues() {
        repository.insertIfAbsent("BTCUSDT", BigDecimal.ONE, FROM);

        var latest = repository.findFirstBySymbolOrderByFetchedAtDesc(SYMBOL);
        var average = repository.findAveragePrice(SYMBOL, FROM, TO);
        var bounds = repository.findFirstAndLast(SYMBOL, FROM, TO);
        var history = repository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(
                SYMBOL, FROM, TO, PageRequest.of(0, 2));

        assertThat(latest).isEmpty();
        assertThat(average).isEmpty();
        assertThat(bounds).isEmpty();
        assertThat(history.getContent()).isEmpty();
    }

    private void insertHistory() {
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, FROM.minusSeconds(1));
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, FROM);
        repository.insertIfAbsent(SYMBOL, BigDecimal.TEN, MIDDLE);
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, TO);
        repository.insertIfAbsent(SYMBOL, BigDecimal.ONE, TO.plusSeconds(1));
        repository.insertIfAbsent("BTCUSDT", BigDecimal.ONE, TO);
    }
}
