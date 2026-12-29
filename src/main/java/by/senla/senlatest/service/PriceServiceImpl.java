package by.senla.senlatest.service;

import by.senla.senlatest.config.BinanceProperties;
import by.senla.senlatest.dto.AveragePriceResponse;
import by.senla.senlatest.dto.PricePageResponse;
import by.senla.senlatest.dto.PriceResponse;
import by.senla.senlatest.dto.TrendResponse;
import by.senla.senlatest.entity.Price;
import by.senla.senlatest.exception.InsufficientPriceDataException;
import by.senla.senlatest.exception.InvalidPriceQueryException;
import by.senla.senlatest.exception.PriceNotFoundException;
import by.senla.senlatest.mapper.PriceMapper;
import by.senla.senlatest.model.PricePeriod;
import by.senla.senlatest.model.Trend;
import by.senla.senlatest.repository.PriceRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PriceServiceImpl implements PriceService {

    private final PriceRepository repository;
    private final BinanceProperties properties;
    private final PriceMapper mapper;

    @Override
    public PriceResponse getLatestPrice() {
        String symbol = properties.symbol();
        return repository.findFirstBySymbolOrderByFetchedAtDesc(symbol)
                .map(mapper::toResponse)
                .orElseThrow(() -> new PriceNotFoundException(symbol));
    }

    @Override
    public AveragePriceResponse getAveragePrice(PricePeriod period) {
        String symbol = properties.symbol();
        return repository.findAveragePrice(symbol, period.from(), period.to())
                .map(AveragePriceResponse::new)
                .orElseThrow(() -> new PriceNotFoundException(symbol));
    }

    @Override
    public PricePageResponse getPrices(PricePeriod period, int page, int size) {
        PageRequest request = PageRequest.of(page, size);
        if (request.getOffset() >= Integer.MAX_VALUE) {
            throw new InvalidPriceQueryException("The requested page offset is too large.");
        }
        Page<Price> prices = repository.findBySymbolAndFetchedAtBetweenOrderByFetchedAtDesc(
                properties.symbol(), period.from(), period.to(), request);
        return mapper.toPageResponse(prices);
    }

    @Override
    public TrendResponse getTrend(PricePeriod period) {
        String symbol = properties.symbol();
        List<Price> bounds = repository.findFirstAndLast(symbol, period.from(), period.to());
        if (bounds.isEmpty()) {
            throw new PriceNotFoundException(symbol);
        }
        if (bounds.size() == 1) {
            throw new InsufficientPriceDataException();
        }
        Trend trend = Trend.between(bounds.get(0).getPrice(), bounds.get(1).getPrice());
        return mapper.toTrendResponse(symbol, period, trend);
    }
}
