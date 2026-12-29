package by.senla.senlatest.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.RecoverableDataAccessException;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.Clock;
import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(BinanceProperties.class)
@EnableScheduling
public class PollingConfiguration {

    private static final int MAX_ATTEMPTS = 3;
    private static final Duration INITIAL_DELAY = Duration.ofSeconds(1);
    private static final Duration MAX_DELAY = Duration.ofSeconds(2);
    private static final int DELAY_MULTIPLIER = 2;

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    public RetryTemplate pollingRetryTemplate() {
        return RetryTemplate.builder()
                .maxAttempts(MAX_ATTEMPTS)
                .exponentialBackoff(INITIAL_DELAY, DELAY_MULTIPLIER, MAX_DELAY)
                .retryOn(List.of(
                        ResourceAccessException.class,
                        HttpServerErrorException.class,
                        TransientDataAccessException.class,
                        RecoverableDataAccessException.class,
                        DataAccessResourceFailureException.class,
                        CannotCreateTransactionException.class,
                        TransactionSystemException.class
                ))
                .build();
    }
}
