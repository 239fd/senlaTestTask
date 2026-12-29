package by.senla.senlatest;

import by.senla.senlatest.repository.PriceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.springframework.test.json.JsonCompareMode.STRICT;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"binance.polling-enabled=false", "binance.symbol=BNBUSDT"})
@AutoConfigureMockMvc
@Import(TestcontainersConfiguration.class)
@Transactional
class PriceApiIntegrationTest {

    private static final String PRICES = "/api/v1/prices";
    private static final Instant FROM = Instant.parse("2026-09-01T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-09-30T23:59:59Z");

    @Autowired
    private MockMvc mvc;

    @Autowired
    private PriceRepository repository;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void latestPreservesPricePrecisionAndShowsUtcSeconds() throws Exception {
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, FROM);
        repository.insertIfAbsent("BNBUSDT", new BigDecimal("612.123456789012345678"), TO.plusMillis(123));
        repository.insertIfAbsent("BTCUSDT", BigDecimal.TEN, TO.plusSeconds(1));

        var response = mvc.perform(get(PRICES + "/latest"));

        response.andExpect(status().isOk())
                .andExpect(content().json("""
                        {"symbol":"BNBUSDT","price":"612.123456789012345678","fetchedAt":"2026-09-30T23:59:59Z"}
                        """, STRICT));
    }

    @Test
    void averageIncludesBothBoundsAndExcludesLaterPrices() throws Exception {
        repository.insertIfAbsent("BNBUSDT", new BigDecimal("10.1"), FROM);
        repository.insertIfAbsent("BNBUSDT", new BigDecimal("10.3"), TO.plusMillis(123));
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, TO.plusSeconds(1));

        var response = mvc.perform(inPeriod("/average"));

        response.andExpect(status().isOk())
                .andExpect(content().json("{\"averagePrice\":10.2}", STRICT));
    }

    @Test
    void timestampFromLatestCanBeUsedAsBothHistoryBounds() throws Exception {
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, TO.minus(1, ChronoUnit.MICROS));
        repository.insertIfAbsent("BNBUSDT", BigDecimal.TEN, TO.plusMillis(123));
        var latest = mvc.perform(get(PRICES + "/latest")).andReturn().getResponse();
        String timestamp = objectMapper.readTree(latest.getContentAsByteArray()).get("fetchedAt").asText();

        var response = mvc.perform(get(PRICES).param("from", timestamp).param("to", timestamp));

        response.andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.items[0].price").value("10"))
                .andExpect(jsonPath("$.items[0].fetchedAt").value(timestamp));
    }

    @Test
    void datesCoverExactlyOneUtcDayIncludingItsLastMicrosecond() throws Exception {
        Instant nextDay = FROM.plus(1, ChronoUnit.DAYS);
        repository.insertIfAbsent("BNBUSDT", BigDecimal.TEN, FROM.minusSeconds(1));
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, FROM);
        repository.insertIfAbsent("BNBUSDT", BigDecimal.TEN, nextDay.minus(1, ChronoUnit.MICROS));
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, nextDay);

        var response = mvc.perform(get(PRICES + "/trend")
                .param("from", "2026-09-01").param("to", "2026-09-01"));

        response.andExpect(status().isOk())
                .andExpect(content().json("""
                        {"symbol":"BNBUSDT","start_date":"2026-09-01","end_date":"2026-09-01","trend":"UPWARD"}
                        """, STRICT));
    }

    @Test
    void historyReturnsNewestPricesFirstWithPageMetadata() throws Exception {
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, FROM);
        repository.insertIfAbsent("BNBUSDT", BigDecimal.TEN, TO.minusSeconds(30));
        repository.insertIfAbsent("BNBUSDT", new BigDecimal("12.50"), TO);

        var response = mvc.perform(inPeriod("").param("page", "0").param("size", "2"));

        response.andExpect(status().isOk())
                .andExpect(content().json("""
                        {
                          "items": [
                            {"symbol":"BNBUSDT","price":"12.5","fetchedAt":"2026-09-30T23:59:59Z"},
                            {"symbol":"BNBUSDT","price":"10","fetchedAt":"2026-09-30T23:59:29Z"}
                          ],
                          "page":0, "size":2, "totalElements":3, "hasNext":true
                        }
                        """, STRICT));
    }

    @Test
    void trendReportsTheRequestedDatesEvenWhenObservationsAreInsideTheInterval() throws Exception {
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, FROM.plus(1, ChronoUnit.DAYS));
        repository.insertIfAbsent("BNBUSDT", BigDecimal.TEN, TO.minus(1, ChronoUnit.DAYS));

        var response = mvc.perform(inPeriod("/trend"));

        response.andExpect(status().isOk())
                .andExpect(content().json("""
                        {"symbol":"BNBUSDT","start_date":"2026-09-01","end_date":"2026-09-30","trend":"UPWARD"}
                        """, STRICT));
    }

    @Test
    void emptyHistoryUsesDefaultPageAndSize() throws Exception {
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, FROM.minusSeconds(1));

        var response = mvc.perform(inPeriod(""));

        response.andExpect(status().isOk())
                .andExpect(content().json("""
                        {"items":[], "page":0, "size":20, "totalElements":0, "hasNext":false}
                        """, STRICT));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/latest", "/average", "/trend"})
    void missingPricesReturnNotFound(String path) throws Exception {
        repository.insertIfAbsent("BTCUSDT", BigDecimal.ONE, FROM);
        var request = path.equals("/latest") ? get(PRICES + path) : inPeriod(path);

        var response = mvc.perform(request);

        response.andExpect(status().isNotFound())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void trendRequiresAtLeastTwoObservations() throws Exception {
        repository.insertIfAbsent("BNBUSDT", BigDecimal.ONE, FROM);

        var response = mvc.perform(inPeriod("/trend"));

        response.andExpect(status().isUnprocessableEntity())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(422));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "/average", "/trend"})
    void reversedIntervalIsRejected(String path) throws Exception {
        var request = get(PRICES + path).param("from", TO.toString()).param("to", FROM.toString());

        var response = mvc.perform(request);

        response.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @ParameterizedTest
    @CsvSource({"-1,20", "0,0", "0,-1", "0,101", "2147483647,20", "2147483647,1", "abc,10", "0,1.5"})
    void invalidPaginationReturnsBadRequest(String page, String size) throws Exception {
        var request = inPeriod("").param("page", page).param("size", size);

        var response = mvc.perform(request);

        response.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-02-29", "2026-09-31T12:00:00Z", "2026-09-01T24:00:00Z",
            "2026-09-01T00:00:00.123Z", "2026-09-01T00:00:00", "2026-09-01T00:00:00+03:00"})
    void datesMustBeValidDaysOrWholeUtcSeconds(String from) throws Exception {
        var request = get(PRICES + "/average").param("from", from).param("to", TO.toString());

        var response = mvc.perform(request);

        response.andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    @ParameterizedTest
    @ValueSource(strings = {"?from=2026-09-01T00:00:00Z", "?to=2026-09-01T00:00:00Z",
            "?from=invalid&to=2026-09-01T00:00:00Z", "?from=2026-09-01T00:00:00Z&to=invalid"})
    void missingOrMalformedDatesReturnBadRequest(String query) throws Exception {
        var request = get(PRICES + "/average" + query);

        var response = mvc.perform(request);

        response.andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    private MockHttpServletRequestBuilder inPeriod(String path) {
        return get(PRICES + path).param("from", FROM.toString()).param("to", TO.toString());
    }
}
