package by.senla.senlatest.model;

import by.senla.senlatest.exception.InvalidPriceQueryException;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.time.temporal.ChronoUnit;

public record PricePeriod(Instant from, Instant to) {

    private static final DateTimeFormatter UTC_TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss'Z'").withResolverStyle(ResolverStyle.STRICT);

    public PricePeriod {
        if (from.isAfter(to)) {
            throw new InvalidPriceQueryException("Parameter 'from' must be earlier than or equal to 'to'.");
        }
    }

    public static PricePeriod parse(String from, String to) {
        Instant start = parseBoundary(from, "from", LocalTime.MIN);
        Instant end = parseBoundary(to, "to", LocalTime.MAX);
        Instant lastMicrosecond = end.truncatedTo(ChronoUnit.SECONDS).plusSeconds(1).minus(1, ChronoUnit.MICROS);
        return new PricePeriod(start, lastMicrosecond);
    }

    private static Instant parseBoundary(String value, String parameter, LocalTime defaultTime) {
        try {
            if (value.length() == 10) {
                return LocalDate.parse(value).atTime(defaultTime).toInstant(ZoneOffset.UTC);
            }
            return LocalDateTime.parse(value, UTC_TIMESTAMP).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException e) {
            throw new InvalidPriceQueryException(
                    "Parameter '" + parameter + "' must use yyyy-MM-dd or yyyy-MM-dd'T'HH:mm:ss'Z'.");
        }
    }
}
