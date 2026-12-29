package by.senla.senlatest.dto;

import by.senla.senlatest.model.Trend;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;

public record TrendResponse(
        String symbol,
        @JsonProperty("start_date") LocalDate startDate,
        @JsonProperty("end_date") LocalDate endDate,
        Trend trend
) {
}
