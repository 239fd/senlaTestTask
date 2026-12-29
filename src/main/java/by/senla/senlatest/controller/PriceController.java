package by.senla.senlatest.controller;

import by.senla.senlatest.dto.AveragePriceResponse;
import by.senla.senlatest.dto.PricePageResponse;
import by.senla.senlatest.dto.PriceResponse;
import by.senla.senlatest.dto.TrendResponse;
import by.senla.senlatest.model.PricePeriod;
import by.senla.senlatest.service.PriceService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/prices")
@RequiredArgsConstructor
public class PriceController {

    private static final int MAX_PAGE_SIZE = 100;

    private final PriceService service;

    @GetMapping("/latest")
    public PriceResponse getLatestPrice() {
        return service.getLatestPrice();
    }

    @GetMapping("/average")
    public AveragePriceResponse getAveragePrice(@RequestParam String from, @RequestParam String to) {
        return service.getAveragePrice(PricePeriod.parse(from, to));
    }

    @GetMapping
    public PricePageResponse getPrices(
            @RequestParam String from,
            @RequestParam String to,
            @RequestParam(defaultValue = "0") @PositiveOrZero int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(MAX_PAGE_SIZE) int size) {
        return service.getPrices(PricePeriod.parse(from, to), page, size);
    }

    @GetMapping("/trend")
    public TrendResponse getTrend(@RequestParam String from, @RequestParam String to) {
        return service.getTrend(PricePeriod.parse(from, to));
    }
}
