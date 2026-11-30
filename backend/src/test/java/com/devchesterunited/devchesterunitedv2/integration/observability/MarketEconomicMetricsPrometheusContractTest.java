package com.devchesterunited.devchesterunitedv2.integration.observability;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

@ActiveProfiles("test")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "management.server.port=0",
        "management.server.address=0.0.0.0",
        "token-market.initialization.auto-start=false"
})
class MarketEconomicMetricsPrometheusContractTest {
    private static final List<String> METRICS = List.of(
            "devchester_market_purchases_total",
            "devchester_market_tokens_traded_total",
            "devchester_market_trade_volume_total");
    private static final Pattern SAMPLE = Pattern.compile(
            "^(devchester_market_(?:purchases|tokens_traded|trade_volume)_total)\\{market=\"(primary|p2p)\"}\\s+.*$");

    @LocalManagementPort
    private int managementPort;

    private final TestRestTemplate restTemplate = new TestRestTemplate();

    @Test
    void exposesEachEconomicCounterForBothFixedMarketsWithoutSensitiveDimensions() {
        ResponseEntity<String> response = restTemplate.getForEntity(
                "http://localhost:" + managementPort + "/actuator/prometheus", String.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        String exposition = response.getBody();
        assertThat(exposition).isNotBlank();
        assertThat(exposition).doesNotContain("devchester_market_purchases_total_total")
                .doesNotContain("devchester_market_tokens_traded_total_total")
                .doesNotContain("devchester_market_trade_volume_total_total");
        METRICS.forEach(metric -> assertMetricHasExactlyBothMarkets(exposition, metric));
    }

    private void assertMetricHasExactlyBothMarkets(String exposition, String metric) {
        List<String> samples = exposition.lines().filter(line -> line.startsWith(metric + "{")).toList();
        assertThat(samples).hasSize(2);
        assertThat(samples).allSatisfy(this::assertOnlyFixedMarketLabel);
        assertThat(samples).anySatisfy(line -> assertThat(line).contains("market=\"primary\""));
        assertThat(samples).anySatisfy(line -> assertThat(line).contains("market=\"p2p\""));
    }

    private void assertOnlyFixedMarketLabel(String sample) {
        Matcher matcher = SAMPLE.matcher(sample);
        assertThat(matcher.matches()).as("Unexpected economic metric dimensions: %s", sample).isTrue();
    }
}
