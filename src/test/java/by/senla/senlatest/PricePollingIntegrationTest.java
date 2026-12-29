package by.senla.senlatest;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.ScenarioMappingBuilder;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.stubbing.Scenario;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneOffset;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.core.WireMockConfiguration.wireMockConfig;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "binance.polling-enabled=true",
        "binance.poll-interval=PT1S",
        "binance.symbol=BNBUSDT"
})
@Import({TestcontainersConfiguration.class, PricePollingIntegrationTest.BinanceStub.class})
@AutoConfigureMockMvc
@DirtiesContext
class PricePollingIntegrationTest {

    @Test
    void scheduledPollingRecoversFromServerErrorAndExposesBothPrices(
            @Autowired MockMvc mvc, @Autowired JdbcTemplate jdbc) throws Exception {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        var history = get("/api/v1/prices")
                .param("from", today.minusDays(1).toString())
                .param("to", today.plusDays(1).toString());

        await().atMost(Duration.ofSeconds(20)).until(() ->
                jdbc.queryForObject("SELECT COUNT(*) FROM prices WHERE symbol = 'BNBUSDT'", Long.class) >= 2);
        var response = mvc.perform(history);

        response.andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.items[0].symbol").value("BNBUSDT"))
                .andExpect(jsonPath("$.items[0].price").value("612.25"))
                .andExpect(jsonPath("$.items[1].price").value("610.15"));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class BinanceStub {

        @Bean(initMethod = "start", destroyMethod = "stop")
        WireMockServer binanceServer() {
            return new WireMockServer(wireMockConfig().dynamicPort());
        }

        @Bean
        DynamicPropertyRegistrar binanceBaseUrl(WireMockServer server) {
            server.stubFor(poll(Scenario.STARTED).willReturn(aResponse().withStatus(503)).willSetStateTo("first"));
            server.stubFor(poll("first").willReturn(okJson("{\"price\":\"610.15\"}")).willSetStateTo("second"));
            server.stubFor(poll("second").willReturn(okJson("{\"price\":\"612.25\"}")).willSetStateTo("done"));
            server.stubFor(poll("done").willReturn(aResponse().withStatus(429).withHeader("Retry-After", "60")));
            return registry -> registry.add("binance.base-url", server::baseUrl);
        }

        private ScenarioMappingBuilder poll(String state) {
            return WireMock.get("/api/v3/avgPrice?symbol=BNBUSDT")
                    .inScenario("Average price polling")
                    .whenScenarioStateIs(state);
        }
    }
}
