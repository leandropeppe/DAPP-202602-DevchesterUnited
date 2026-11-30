package com.devchesterunited.devchesterunitedv2.service.interfaces.market;

import java.math.BigDecimal;

/** Puerto de observabilidad para registrar compras confirmadas de mercado. */
public interface MarketEconomicMetricsRecorder {
    void recordPrimaryPurchase(Long quantity, BigDecimal totalAmount);

    void recordP2pPurchase(Long quantity, BigDecimal totalAmount);
}
