package by.senla.senlatest.repository;

import by.senla.senlatest.entity.Price;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.NativeQuery;
import org.springframework.data.repository.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface PriceRepository extends Repository<Price, Long> {

    @Transactional
    @Modifying
    @NativeQuery("""
            INSERT INTO prices (symbol, price, fetched_at)
            VALUES (:symbol, :price, :fetchedAt)
            ON CONFLICT (symbol, fetched_at) DO NOTHING
            """)
    int insertIfAbsent(String symbol, BigDecimal price, Instant fetchedAt);

    Optional<Price> findFirstBySymbolOrderByFetchedAtDesc(String symbol);

    Page<Price> findBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(
            String symbol, Instant from, Instant to, Pageable pageable);

    @NativeQuery("""
            SELECT AVG(price)
            FROM prices
            WHERE symbol = :symbol AND fetched_at BETWEEN :from AND :to
            """)
    Optional<BigDecimal> findAveragePrice(String symbol, Instant from, Instant to);

    @NativeQuery("""
            (SELECT * FROM prices
             WHERE symbol = :symbol AND fetched_at BETWEEN :from AND :to
             ORDER BY fetched_at ASC LIMIT 1)
            UNION
            (SELECT * FROM prices
             WHERE symbol = :symbol AND fetched_at BETWEEN :from AND :to
             ORDER BY fetched_at DESC LIMIT 1)
            ORDER BY fetched_at
            """)
    List<Price> findFirstAndLast(String symbol, Instant from, Instant to);
}
