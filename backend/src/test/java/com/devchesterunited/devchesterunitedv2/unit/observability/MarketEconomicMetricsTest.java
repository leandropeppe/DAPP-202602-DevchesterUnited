package com.devchesterunited.devchesterunitedv2.unit.observability;

import com.devchesterunited.devchesterunitedv2.configuration.observability.MarketEconomicMetrics;
import io.micrometer.core.instrument.Meter;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class MarketEconomicMetricsTest {
    private static final String PURCHASES = "devchester.market.purchases";
    private static final String TOKENS = "devchester.market.tokens.traded";
    private static final String VOLUME = "devchester.market.trade.volume";

    @AfterEach
    void clearTransactionSynchronization() {
        TransactionSynchronizationManager.setActualTransactionActive(false);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void registersSixFixedCountersWithZeroInitialValues() {
        {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            new MarketEconomicMetrics(registry);

            assertThat(registry.getMeters()).hasSize(6);
            assertCounter(registry, PURCHASES, "primary", 0D);
            assertCounter(registry, PURCHASES, "p2p", 0D);
            assertCounter(registry, TOKENS, "primary", 0D);
            assertCounter(registry, TOKENS, "p2p", 0D);
            assertCounter(registry, VOLUME, "primary", 0D);
            assertCounter(registry, VOLUME, "p2p", 0D);
            assertThat(registry.getMeters()).allSatisfy(this::assertOnlyMarketTag);
        }
    }

    @Test
    void accumulatesEachMarketIndependentlyAndConvertsBigDecimalOnlyAtMicrometerBoundary() {
        {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            MarketEconomicMetrics metrics = new MarketEconomicMetrics(registry);

            metrics.recordPrimaryPurchase(2L, new BigDecimal("2.50"));
            metrics.recordPrimaryPurchase(3L, new BigDecimal("3.75"));
            metrics.recordP2pPurchase(4L, new BigDecimal("10.125"));

            assertCounter(registry, PURCHASES, "primary", 2D);
            assertCounter(registry, TOKENS, "primary", 5D);
            assertCounter(registry, VOLUME, "primary", 6.25D);
            assertCounter(registry, PURCHASES, "p2p", 1D);
            assertCounter(registry, TOKENS, "p2p", 4D);
            assertCounter(registry, VOLUME, "p2p", 10.125D);
        }
    }

    @Test
    void defersTheIncrementUntilAfterCommitWhenTransactionSynchronizationIsActive() {
        {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            MarketEconomicMetrics metrics = new MarketEconomicMetrics(registry);
            TransactionSynchronizationManager.initSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(true);

            metrics.recordPrimaryPurchase(2L, new BigDecimal("2.50"));

            assertCounter(registry, PURCHASES, "primary", 0D);
            TransactionSynchronizationManager.getSynchronizations()
                    .forEach(TransactionSynchronization::afterCommit);
            assertCounter(registry, PURCHASES, "primary", 1D);
            assertCounter(registry, TOKENS, "primary", 2D);
            assertCounter(registry, VOLUME, "primary", 2.5D);
        }
    }

    @Test
    void doesNotIncrementWhenAnActiveTransactionCannotProvideSynchronization() {
        {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            MarketEconomicMetrics metrics = new MarketEconomicMetrics(registry);
            TransactionSynchronizationManager.setActualTransactionActive(true);

            metrics.recordP2pPurchase(2L, new BigDecimal("5.00"));

            assertCounter(registry, PURCHASES, "p2p", 0D);
            assertCounter(registry, TOKENS, "p2p", 0D);
            assertCounter(registry, VOLUME, "p2p", 0D);
        }
    }

    @Test
    void isolatesInstrumentationFailuresWithoutPropagatingThem() {
        {
            SimpleMeterRegistry registry = new SimpleMeterRegistry();
            MarketEconomicMetrics metrics = new MarketEconomicMetrics(registry);

            assertThatCode(() -> metrics.recordPrimaryPurchase(1L, null)).doesNotThrowAnyException();
            assertCounter(registry, PURCHASES, "primary", 1D);
        }
    }

    private void assertOnlyMarketTag(Meter meter) {
        Set<String> tagKeys = meter.getId().getTags().stream().map(tag -> tag.getKey())
                .collect(java.util.stream.Collectors.toSet());
        assertThat(tagKeys).containsExactly("market");
        assertThat(meter.getId().getTag("market")).isIn("primary", "p2p");
    }

    private void assertCounter(SimpleMeterRegistry registry, String name, String market,
            double expected) {
        assertThat(registry.get(name).tag("market", market).counter().count())
                .isEqualTo(expected);
    }
}
