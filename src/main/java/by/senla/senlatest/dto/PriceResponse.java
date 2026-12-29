package by.senla.senlatest.dto;

import java.time.Instant;

public record PriceResponse(String symbol, String price, Instant fetchedAt) {
}
