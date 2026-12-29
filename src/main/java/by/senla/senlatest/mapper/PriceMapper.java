package by.senla.senlatest.mapper;

import by.senla.senlatest.dto.PricePageResponse;
import by.senla.senlatest.dto.PriceResponse;
import by.senla.senlatest.dto.TrendResponse;
import by.senla.senlatest.entity.Price;
import by.senla.senlatest.model.PricePeriod;
import by.senla.senlatest.model.Trend;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;

@Component
public class PriceMapper {

    public PriceResponse toResponse(Price observation) {
        return new PriceResponse(
                observation.getSymbol(),
                observation.getPrice().stripTrailingZeros().toPlainString(),
                observation.getFetchedAt().truncatedTo(ChronoUnit.SECONDS)
        );
    }

    public PricePageResponse toPageResponse(Page<Price> prices) {
        return new PricePageResponse(
                prices.stream().map(this::toResponse).toList(),
                prices.getNumber(),
                prices.getSize(),
                prices.getTotalElements(),
                prices.hasNext()
        );
    }

    public TrendResponse toTrendResponse(String symbol, PricePeriod period, Trend trend) {
        return new TrendResponse(
                symbol,
                LocalDate.ofInstant(period.from(), ZoneOffset.UTC),
                LocalDate.ofInstant(period.to(), ZoneOffset.UTC),
                trend
        );
    }
}
