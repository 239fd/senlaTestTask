package by.senla.senlatest.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.time.DurationMin;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.time.Duration;

@Validated
@ConfigurationProperties(prefix = "binance")
public record BinanceProperties(
        @NotNull URI baseUrl,
        @NotBlank @Size(max = 20) String symbol,
        @NotNull @DurationMin(seconds = 1) Duration pollInterval,
        @NotNull @DurationMin(seconds = 1) Duration rateLimitBackoff,
        boolean pollingEnabled
) {
}
