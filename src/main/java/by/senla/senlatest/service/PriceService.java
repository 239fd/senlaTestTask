package by.senla.senlatest.service;

import by.senla.senlatest.dto.AveragePriceResponse;
import by.senla.senlatest.dto.PricePageResponse;
import by.senla.senlatest.dto.PriceResponse;
import by.senla.senlatest.dto.TrendResponse;
import by.senla.senlatest.model.PricePeriod;

public interface PriceService {

    PriceResponse getLatestPrice();

    AveragePriceResponse getAveragePrice(PricePeriod period);

    PricePageResponse getPrices(PricePeriod period, int page, int size);

    TrendResponse getTrend(PricePeriod period);
}
