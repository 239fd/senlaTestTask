package by.senla.senlatest.config;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.ConfigurationPropertiesBindException;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class BinancePropertiesTest {

    @ParameterizedTest
    @ValueSource(strings = {"binance.polling-enabled=treu", "binance.poll-interval=PT0.5S",
            "binance.poll-interval=PT0S", "binance.rate-limit-backoff=PT0S"})
    void invalidPollingSettingsFailAtStartup(String invalidSetting) {
        var runner = new ApplicationContextRunner()
                .withUserConfiguration(PollingConfiguration.class)
                .withPropertyValues("binance.base-url=https://binance.test", "binance.symbol=BNBUSDT",
                        "binance.polling-enabled=true", "binance.poll-interval=PT30S",
                        "binance.rate-limit-backoff=PT2M", invalidSetting);

        runner.run(context -> {
            Throwable failure = context.getStartupFailure();

            assertThat(failure).isInstanceOf(ConfigurationPropertiesBindException.class);
        });
    }
}
