package com.devchesterunited.devchesterunitedv2.integration.observability;

import com.devchesterunited.devchesterunitedv2.configuration.observability.MarketEconomicMetrics;
import com.devchesterunited.devchesterunitedv2.exception.TokenMarketException;
import com.devchesterunited.devchesterunitedv2.service.dto.market.MarketP2PCancelCommand;
import com.devchesterunited.devchesterunitedv2.service.dto.market.MarketP2POfferCommand;
import com.devchesterunited.devchesterunitedv2.service.dto.market.MarketP2PPurchaseCommand;
import com.devchesterunited.devchesterunitedv2.service.dto.market.MarketP2PQuoteIdentity;
import com.devchesterunited.devchesterunitedv2.service.dto.market.MarketPurchaseRequest;
import com.devchesterunited.devchesterunitedv2.service.interfaces.market.MarketP2PCancellationService;
import com.devchesterunited.devchesterunitedv2.service.interfaces.market.MarketP2POfferService;
import com.devchesterunited.devchesterunitedv2.service.interfaces.market.MarketP2PPurchaseService;
import com.devchesterunited.devchesterunitedv2.service.interfaces.market.MarketPurchaseService;
import com.devchesterunited.devchesterunitedv2.support.PostgresTestSupport;
import com.devchesterunited.devchesterunitedv2.support.fixtures.market.MarketP2PFixtureBuilder;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest(properties = "token-market.initialization.auto-start=false")
class MarketEconomicMetricsIntegrationTest extends PostgresTestSupport {
    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 10, 15, 12, 0, 0, 0,
            ZoneOffset.UTC);
    private static final String PASSWORD_HASH =
            "$2a$10$7EqJtq98hPqEX7fNZaFWoO5V5f3n0e0D8n8f2h5x0M5K2Qf7tQm2S";

    @Autowired private JdbcTemplate jdbc;
    @Autowired private MeterRegistry registry;
    @Autowired private MarketEconomicMetrics economicMetrics;
    @Autowired private MarketPurchaseService primaryPurchases;
    @Autowired private MarketP2POfferService offers;
    @Autowired private MarketP2PPurchaseService p2pPurchases;
    @Autowired private MarketP2PCancellationService cancellations;

    private UUID primaryUserId;
    private UUID primaryPlayerId;
    private UUID primaryQuoteId;
    private MarketP2PFixtureBuilder.FixtureUser seller;
    private MarketP2PFixtureBuilder.FixtureUser buyer;
    private MarketP2PFixtureBuilder.FixturePlayer p2pPlayer;
    private MarketP2PFixtureBuilder.FixtureQuote p2pQuote;

    @BeforeEach
    void fixture() {
        createPrimaryFixture();
        createP2pFixture();
    }

    @AfterEach
    void cleanFixture() {
        if (primaryPlayerId != null && p2pPlayer != null) {
            limpiarJugadoresYDependencias(jdbc, primaryPlayerId, p2pPlayer.id());
        }
        if (primaryUserId != null) {
            limpiarUsuarioYDependencias(jdbc, primaryUserId);
        }
        if (seller != null && buyer != null) {
            limpiarUsuarioYDependencias(jdbc, seller.id());
            limpiarUsuarioYDependencias(jdbc, buyer.id());
        }
    }

    @Test
    void confirmedPrimaryPurchaseCommitsExactlyOneEconomicDeltaAndReplayOrRejectionDoesNot() {
        MarketSnapshot before = snapshot();
        MarketPurchaseRequest request = primaryRequest("economic-primary-confirmed", 2L);

        primaryPurchases.comprar(request);
        assertDelta(before, "primary", 1D, 2D, 2.5D);
        assertDelta(before, "p2p", 0D, 0D, 0D);

        primaryPurchases.comprar(request);
        assertDelta(before, "primary", 1D, 2D, 2.5D);

        jdbc.update("UPDATE market_credit_accounts SET balance = 1.00 WHERE user_id = ?", primaryUserId);
        assertThatThrownBy(() -> primaryPurchases.comprar(primaryRequest("economic-primary-rejected", 2L)))
                .isInstanceOf(TokenMarketException.class);
        assertDelta(before, "primary", 1D, 2D, 2.5D);
    }

    @Test
    void p2pPurchaseCommitsOnlyAfterCommitAndOfferPublicationOrCancellationDoNotCount() {
        MarketSnapshot before = snapshot();
        var offer = offers.publicar(new MarketP2POfferCommand(seller.id(), p2pPlayer.id(), 4L,
                "economic-p2p-offer"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM market_p2p_offers WHERE id = ?",
                Long.class, offer.offerId())).isOne();
        assertThat(snapshot()).isEqualTo(before);

        MarketP2PPurchaseCommand purchase = p2pRequest("economic-p2p-confirmed", offer.offerId(), 2L);
        p2pPurchases.comprar(purchase);
        assertDelta(before, "p2p", 1D, 2D, 5D);
        assertDelta(before, "primary", 0D, 0D, 0D);

        p2pPurchases.comprar(purchase);
        assertDelta(before, "p2p", 1D, 2D, 5D);

        cancellations.cancelar(new MarketP2PCancelCommand(seller.id(), offer.offerId(),
                "economic-p2p-cancel"));
        assertDelta(before, "p2p", 1D, 2D, 5D);
    }

    @Test
    void rejectedAndRolledBackP2pPurchasesDoNotRunTheAfterCommitMetricCallback() {
        MarketSnapshot before = snapshot();
        var offer = offers.publicar(new MarketP2POfferCommand(seller.id(), p2pPlayer.id(), 4L,
                "economic-p2p-rollback-offer"));
        jdbc.update("UPDATE market_credit_accounts SET balance = 1.00 WHERE user_id = ?", buyer.id());
        assertThatThrownBy(() -> p2pPurchases.comprar(p2pRequest("economic-p2p-rejected",
                offer.offerId(), 1L))).isInstanceOf(TokenMarketException.class);
        assertThat(snapshot()).isEqualTo(before);

        jdbc.update("UPDATE market_credit_accounts SET balance = 100.00 WHERE user_id = ?", buyer.id());
        installP2pFailureTrigger();
        try {
            assertThatThrownBy(() -> p2pPurchases.comprar(p2pRequest("economic-p2p-rollback",
                    offer.offerId(), 1L))).isInstanceOf(DataAccessException.class);
        } finally {
            removeP2pFailureTrigger();
        }
        assertThat(snapshot()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM market_p2p_trades WHERE offer_id = ?",
                Long.class, offer.offerId())).isZero();
    }

    @Test
    void rolledBackPrimaryPurchaseDoesNotPersistOrIncrementEconomicMetrics() {
        MarketSnapshot before = snapshot();
        installPrimaryFailureTrigger();

        try {
            assertThatThrownBy(() -> primaryPurchases.comprar(primaryRequest(
                    "economic-primary-rollback", 2L))).isInstanceOf(DataAccessException.class);
        } finally {
            removePrimaryFailureTrigger();
        }

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM market_confirmed_transactions "
                + "WHERE user_id = ? AND player_id = ?", Long.class, primaryUserId,
                primaryPlayerId)).isZero();
        assertThat(jdbc.queryForObject("SELECT balance FROM market_credit_accounts WHERE user_id = ?",
                BigDecimal.class, primaryUserId)).isEqualByComparingTo("100.00");
        assertThat(jdbc.queryForObject("SELECT inventory_quantity FROM market_token_issuances "
                + "WHERE player_id = ?", Long.class, primaryPlayerId)).isEqualTo(100L);
        assertDelta(before, "primary", 0D, 0D, 0D);
        assertDelta(before, "p2p", 0D, 0D, 0D);
    }

    @Test
    void primaryPurchasePersistsWhenRealInstrumentationFails() {
        MarketSnapshot before = snapshot();
        try (InstrumentationFailure ignored = failInstrumentation("primary")) {
            var result = primaryPurchases.comprar(primaryRequest("economic-primary-metrics-failure",
                    2L));

            assertThat(result.transaccionId()).isNotNull();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM market_confirmed_transactions "
                    + "WHERE id = ?", Long.class, result.transaccionId())).isOne();
        }

        assertThat(jdbc.queryForObject("SELECT balance FROM market_credit_accounts WHERE user_id = ?",
                BigDecimal.class, primaryUserId)).isEqualByComparingTo("97.50");
        assertThat(jdbc.queryForObject("SELECT inventory_quantity FROM market_token_issuances "
                + "WHERE player_id = ?", Long.class, primaryPlayerId)).isEqualTo(98L);
        assertDelta(before, "primary", 0D, 0D, 0D);
        assertDelta(before, "p2p", 0D, 0D, 0D);
    }

    @Test
    void p2pPurchasePersistsWhenRealInstrumentationFails() {
        var offer = offers.publicar(new MarketP2POfferCommand(seller.id(), p2pPlayer.id(), 4L,
                "economic-p2p-metrics-failure-offer"));
        MarketSnapshot before = snapshot();
        try (InstrumentationFailure ignored = failInstrumentation("p2p")) {
            var result = p2pPurchases.comprar(p2pRequest("economic-p2p-metrics-failure",
                    offer.offerId(), 2L));

            assertThat(result.tradeId()).isNotNull();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM market_p2p_trades WHERE id = ?",
                    Long.class, result.tradeId())).isOne();
        }

        assertThat(jdbc.queryForObject("SELECT balance FROM market_credit_accounts WHERE user_id = ?",
                BigDecimal.class, buyer.id())).isEqualByComparingTo("95.00");
        assertThat(jdbc.queryForObject("SELECT balance FROM market_credit_accounts WHERE user_id = ?",
                BigDecimal.class, seller.id())).isEqualByComparingTo("5.00");
        assertThat(jdbc.queryForObject("SELECT remaining_quantity FROM market_p2p_offers WHERE id = ?",
                Long.class, offer.offerId())).isEqualTo(2L);
        assertDelta(before, "primary", 0D, 0D, 0D);
        assertDelta(before, "p2p", 0D, 0D, 0D);
    }

    private void createPrimaryFixture() {
        primaryUserId = UUID.randomUUID();
        primaryPlayerId = UUID.randomUUID();
        primaryQuoteId = UUID.randomUUID();
        UUID teamId = jdbc.queryForObject("SELECT id FROM equipos ORDER BY id LIMIT 1", UUID.class);
        UUID counterparty = findOrCreateSuperuser();
        jdbc.update("INSERT INTO market_state (id, status, epoch, created_at, updated_at) "
                + "VALUES (1, 'READY', 2, ?, ?) ON CONFLICT (id) DO UPDATE SET status = 'READY', "
                + "updated_at = EXCLUDED.updated_at", NOW, NOW);
        jdbc.update("INSERT INTO usuarios (id, username, email, password_hash, created_at, updated_at) "
                + "VALUES (?, ?, ?, ?, ?, ?)", primaryUserId, "economic" + primaryUserId,
                primaryUserId + "@example.test", PASSWORD_HASH, NOW, NOW);
        jdbc.update("INSERT INTO jugadores (id, name, position, jersey_number, nationality, team_id, "
                + "is_active, created_at, updated_at) VALUES (?, 'Economic Primary', 'Forward', 9, "
                + "'Argentina', ?, TRUE, ?, ?)", primaryPlayerId, teamId, NOW, NOW);
        jdbc.update("INSERT INTO market_credit_accounts (id, user_id, counterparty_id, balance, created_at, updated_at) "
                + "VALUES (?, ?, NULL, 100.00, ?, ?)", UUID.randomUUID(), primaryUserId, NOW, NOW);
        jdbc.update("INSERT INTO market_credit_accounts (id, user_id, counterparty_id, balance, created_at, updated_at) "
                + "VALUES (?, NULL, ?, 0.00, ?, ?) ON CONFLICT DO NOTHING", UUID.randomUUID(), counterparty, NOW, NOW);
        jdbc.update("INSERT INTO market_token_issuances (player_id, counterparty_id, issued_quantity, inventory_quantity, created_at, updated_at) "
                + "VALUES (?, ?, 100, 100, ?, ?)", primaryPlayerId, counterparty, NOW, NOW);
        jdbc.update("INSERT INTO market_quote_versions (quote_id, version, player_id, price_per_token, published_at, valid_from, validity_status, created_at) "
                + "VALUES (?, 1, ?, 1.25, ?, ?, 'VALID', ?)", primaryQuoteId, primaryPlayerId, NOW, NOW, NOW);
        jdbc.update("INSERT INTO market_quote_headers (player_id, quote_id, current_version, updated_at, validity_status) "
                + "VALUES (?, ?, 1, ?, 'VALID')", primaryPlayerId, primaryQuoteId, NOW);
    }

    private void createP2pFixture() {
        MarketP2PFixtureBuilder builder = new MarketP2PFixtureBuilder(jdbc);
        seller = builder.createUser("economic-seller", BigDecimal.ZERO.setScale(2));
        buyer = builder.createUser("economic-buyer", new BigDecimal("100.00"));
        p2pPlayer = builder.createPlayer("Economic P2P");
        builder.createHolding(seller, p2pPlayer, 10L, new BigDecimal("10.00000000"));
        builder.createHolding(buyer, p2pPlayer, 0L, BigDecimal.ZERO.setScale(8));
        p2pQuote = builder.createQuote(p2pPlayer, new BigDecimal("2.50"), 1L);
    }

    private UUID findOrCreateSuperuser() {
        List<UUID> found = jdbc.query("SELECT id FROM market_counterparties WHERE counterparty_type = 'SUPERUSER' LIMIT 1",
                (rs, row) -> rs.getObject(1, UUID.class));
        if (!found.isEmpty()) {
            return found.get(0);
        }
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO market_counterparties (id, counterparty_type, display_name, created_at) "
                + "VALUES (?, 'SUPERUSER', 'Economic Metrics', ?)", id, NOW);
        return id;
    }

    private MarketPurchaseRequest primaryRequest(String key, long quantity) {
        return new MarketPurchaseRequest(primaryUserId, key, primaryPlayerId, quantity, primaryQuoteId, 1L);
    }

    private MarketP2PPurchaseCommand p2pRequest(String key, UUID offerId, long quantity) {
        return new MarketP2PPurchaseCommand(buyer.id(), key, offerId, p2pPlayer.id(), quantity,
                new MarketP2PQuoteIdentity(p2pQuote.quoteId(), p2pQuote.version()));
    }

    private MarketSnapshot snapshot() {
        return new MarketSnapshot(value("devchester.market.purchases", "primary"),
                value("devchester.market.tokens.traded", "primary"),
                value("devchester.market.trade.volume", "primary"),
                value("devchester.market.purchases", "p2p"),
                value("devchester.market.tokens.traded", "p2p"),
                value("devchester.market.trade.volume", "p2p"));
    }

    private void assertDelta(MarketSnapshot before, String market, double purchases, double tokens,
            double volume) {
        MarketSnapshot after = snapshot();
        if ("primary".equals(market)) {
            assertThat(after.primaryPurchases() - before.primaryPurchases()).isEqualTo(purchases);
            assertThat(after.primaryTokens() - before.primaryTokens()).isEqualTo(tokens);
            assertThat(after.primaryVolume() - before.primaryVolume()).isEqualTo(volume);
            return;
        }
        assertThat(after.p2pPurchases() - before.p2pPurchases()).isEqualTo(purchases);
        assertThat(after.p2pTokens() - before.p2pTokens()).isEqualTo(tokens);
        assertThat(after.p2pVolume() - before.p2pVolume()).isEqualTo(volume);
    }

    private double value(String name, String market) {
        return registry.get(name).tag("market", market).counter().count();
    }

    private void installP2pFailureTrigger() {
        jdbc.execute("CREATE OR REPLACE FUNCTION test_economic_metrics_fail() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'forced test rollback'; END; $$");
        jdbc.execute("CREATE TRIGGER trg_test_economic_metrics_fail BEFORE INSERT ON market_p2p_trade_entries "
                + "FOR EACH ROW EXECUTE FUNCTION test_economic_metrics_fail()");
    }

    private void removeP2pFailureTrigger() {
        jdbc.execute("DROP TRIGGER IF EXISTS trg_test_economic_metrics_fail ON market_p2p_trade_entries");
        jdbc.execute("DROP FUNCTION IF EXISTS test_economic_metrics_fail()");
    }

    private void installPrimaryFailureTrigger() {
        jdbc.execute("CREATE OR REPLACE FUNCTION test_primary_economic_metrics_fail() RETURNS trigger "
                + "LANGUAGE plpgsql AS $$ BEGIN RAISE EXCEPTION 'forced primary rollback'; END; $$");
        jdbc.execute("CREATE TRIGGER trg_test_primary_economic_metrics_fail BEFORE INSERT ON "
                + "market_confirmed_transactions FOR EACH ROW EXECUTE FUNCTION "
                + "test_primary_economic_metrics_fail()");
    }

    private void removePrimaryFailureTrigger() {
        jdbc.execute("DROP TRIGGER IF EXISTS trg_test_primary_economic_metrics_fail ON "
                + "market_confirmed_transactions");
        jdbc.execute("DROP FUNCTION IF EXISTS test_primary_economic_metrics_fail()");
    }

    private InstrumentationFailure failInstrumentation(String market) {
        try {
            String counterField = counterField(market);
            Object original = ReflectionTestUtils.getField(economicMetrics, counterField);
            Method purchases = original.getClass().getDeclaredMethod("purchases");
            purchases.setAccessible(true);
            Counter delegate = (Counter) purchases.invoke(original);
            Constructor<?> constructor = original.getClass().getDeclaredConstructors()[0];
            constructor.setAccessible(true);
            Counter failing = failingCounter(delegate);
            Object replacement = constructor.newInstance(failing, failing, failing);
            ReflectionTestUtils.setField(economicMetrics, counterField, replacement);
            return new InstrumentationFailure(economicMetrics, counterField, original);
        } catch (ReflectiveOperationException exception) {
            throw new IllegalStateException("No se pudo preparar el fallo de instrumentacion.", exception);
        }
    }

    private static String counterField(String market) {
        return switch (market) {
            case "primary" -> "primaryMetrics";
            case "p2p" -> "p2pMetrics";
            default -> throw new IllegalArgumentException("Mercado de instrumentacion no soportado.");
        };
    }

    private Counter failingCounter(Counter delegate) {
        return new Counter() {
            @Override
            public void increment(double amount) {
                throw new IllegalStateException("forced instrumentation failure");
            }

            @Override
            public double count() {
                return delegate.count();
            }

            @Override
            public Id getId() {
                return delegate.getId();
            }
        };
    }

    private static final class InstrumentationFailure implements AutoCloseable {
        private final MarketEconomicMetrics metrics;
        private final String market;
        private final Object original;

        private InstrumentationFailure(MarketEconomicMetrics metrics, String market, Object original) {
            this.metrics = metrics;
            this.market = market;
            this.original = original;
        }

        @Override
        public void close() {
            ReflectionTestUtils.setField(metrics, market, original);
        }
    }

    private record MarketSnapshot(double primaryPurchases, double primaryTokens, double primaryVolume,
            double p2pPurchases, double p2pTokens, double p2pVolume) { }
}
