package by.senla.senlatest;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "binance.polling-enabled=false")
@Import(TestcontainersConfiguration.class)
class SenlaTestApplicationTests {

    @Test
    void applicationAppliesPricesMigrationOnStartup(@Autowired JdbcTemplate jdbc) {
        String migrationId = "001-create-prices";

        Integer executions = jdbc.queryForObject(
                "SELECT COUNT(*) FROM databasechangelog WHERE id = ?", Integer.class, migrationId);

        assertThat(executions).isOne();
    }
}
