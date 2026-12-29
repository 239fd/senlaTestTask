package by.senla.senlatest.scheduler;

import by.senla.senlatest.service.PricePollingService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnBooleanProperty("binance.polling-enabled")
public class PricePollingScheduler {

    private final PricePollingService pollingService;

    @Scheduled(fixedDelayString = "${binance.poll-interval}")
    public void poll() {
        pollingService.fetchAndSavePrice();
    }
}
