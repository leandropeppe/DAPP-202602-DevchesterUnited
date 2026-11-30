package com.devchesterunited.devchesterunitedv2.configuration.observability;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import com.devchesterunited.devchesterunitedv2.service.interfaces.market.MarketEconomicMetricsRecorder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;

/** Registra indicadores económicos agregados después del commit efectivo. */
@Component
public class MarketEconomicMetrics implements MarketEconomicMetricsRecorder {
    private static final String MARKET = "market";
    private static final String PRIMARY = "primary";
    private static final String P2P = "p2p";
    private static final String PURCHASES = "devchester.market.purchases";
    private static final String TOKENS_TRADED = "devchester.market.tokens.traded";
    private static final String TRADE_VOLUME = "devchester.market.trade.volume";

    private final MarketCounters primaryMetrics;
    private final MarketCounters p2pMetrics;

    public MarketEconomicMetrics(MeterRegistry registry) {
        primaryMetrics = registerCounters(registry, PRIMARY);
        p2pMetrics = registerCounters(registry, P2P);
    }

    public void recordPrimaryPurchase(Long quantity, BigDecimal totalAmount) {
        recordConfirmedPurchase(primaryMetrics, quantity, totalAmount);
    }

    public void recordP2pPurchase(Long quantity, BigDecimal totalAmount) {
        recordConfirmedPurchase(p2pMetrics, quantity, totalAmount);
    }

    private void recordConfirmedPurchase(MarketCounters counters, Long quantity,
            BigDecimal totalAmount) {
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            registerAfterCommit(counters, quantity, totalAmount);
            return;
        }
        incrementSafely(counters, quantity, totalAmount);
    }

    private void registerAfterCommit(MarketCounters counters, Long quantity,
            BigDecimal totalAmount) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            return;
        }
        try {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    incrementSafely(counters, quantity, totalAmount);
                }
            });
        } catch (RuntimeException ignored) {
            // La observabilidad es best effort y no altera una compra confirmada.
        }
    }

    private void incrementSafely(MarketCounters counters, Long quantity, BigDecimal totalAmount) {
        try {
            counters.purchases().increment();
            counters.tokensTraded().increment(quantity.doubleValue());
            counters.tradeVolume().increment(totalAmount.doubleValue());
        } catch (RuntimeException ignored) {
            // La observabilidad es best effort y no altera una compra confirmada.
        }
    }

    private static MarketCounters registerCounters(MeterRegistry registry, String market) {
        return new MarketCounters(
                Counter.builder(PURCHASES).tag(MARKET, market).register(registry),
                Counter.builder(TOKENS_TRADED).tag(MARKET, market).register(registry),
                Counter.builder(TRADE_VOLUME).tag(MARKET, market).register(registry));
    }

    private record MarketCounters(Counter purchases, Counter tokensTraded, Counter tradeVolume) { }
}
