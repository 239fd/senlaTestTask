package by.senla.senlatest.controller;

import by.senla.senlatest.service.PriceService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.CannotCreateTransactionException;

import java.util.stream.Stream;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PriceController.class)
class PriceControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private PriceService service;

    @ParameterizedTest
    @MethodSource("databaseFailures")
    void databaseOutageReturnsServiceUnavailableWithoutConnectionDetails(RuntimeException failure) throws Exception {
        given(service.getLatestPrice()).willThrow(failure);

        var response = mvc.perform(get("/api/v1/prices/latest"));

        response.andExpect(status().isServiceUnavailable())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(503))
                .andExpect(jsonPath("$.detail").isNotEmpty())
                .andExpect(content().string(not(containsString(failure.getMessage()))));
    }

    private static Stream<RuntimeException> databaseFailures() {
        String message = "Connection refused at db.internal:5432";
        return Stream.of(new CannotCreateTransactionException(message),
                new DataAccessResourceFailureException(message),
                new TransientDataAccessResourceException(message));
    }
}
