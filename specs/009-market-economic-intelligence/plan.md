# Implementation Plan: Market Economic Intelligence

**Branch**: `feature/market-economic-intelligence` | **Date**: 2026-11-29 | **Spec**: [spec.md](./spec.md)

## Summary

Añadir un único componente de observabilidad de mercado que registre seis contadores
de baja cardinalidad después del commit efectivo, ampliar el dashboard existente con
ocho paneles PromQL y probar tanto semántica transaccional como exposición.

## Technical Context

**Language/Version**: Java 21; Spring Boot 3.5.16.
**Primary Dependencies**: Spring Boot Actuator, Micrometer Prometheus; ya existentes.
**Storage**: No aplica; los contadores viven en memoria y no se modificará PostgreSQL.
**Testing**: JUnit 5, Mockito, Spring Boot Test, Testcontainers/PostgreSQL, MockMvc.
**Target Platform**: backend Docker y stack local Prometheus/Grafana existente.
**Project Type**: aplicación web backend con dashboard aprovisionado.
**Constraints**: sin dependencias, endpoints, migraciones, Docker Compose, puertos,
redes, seguridad, auditoría, scraping ni frontend; una etiqueta cerrada; sin polling DB.
**Scope**: un componente Java, dos puntos de integración, pruebas focalizadas y un
dashboard existente ampliado.

## Constitution Check

| Gate | Resultado | Evidencia / medida |
|---|---|---|
| Capas | PASS | Componente transversal en `configuration/observability`; no introduce acceso de controller a repositorios. |
| Consistencia transaccional | PASS condicionado | Registrar sólo después del commit efectivo; pruebas deberán demostrar commit y rollback. |
| Seguridad | PASS | Sin datos sensibles ni etiquetas dinámicas; se reutiliza Actuator ya restringido. |
| Pruebas | PASS | Plan incluye unitarias, integración, contrato y regresión. |
| Complejidad | PASS condicionado | Ningún constructor/método nuevo superará seis parámetros; no agrandar constructores ya extensos. |
| Infraestructura | PASS | No modifica Compose, redes, puertos ni dependencias. |

**Revisión post-diseño**: PASS. No hay excepciones de complejidad previstas.

### Revisión G04-C de parámetros

- `MarketEconomicMetrics`: constructor de 1 parámetro; métodos públicos de 2 parámetros.
- Constructor inyectado de `MarketPurchaseServiceImpl`: 6 parámetros.
- Constructor de `MarketP2PPurchaseExecutionServiceImpl`: 4 parámetros.
- La sobrecarga de compatibilidad de `MarketPurchaseServiceImpl` ya tenía 9 parámetros
  antes de esta feature. Su firma no se amplió; se mantiene exclusivamente para pruebas
  unitarias heredadas y no instrumenta esas instancias directas.

## Architecture

```text
Compra primaria/P2P nueva confirmada
              |
              v
MarketEconomicMetrics.recordConfirmedPurchase(...)
              |
    sincronización transaccional activa?
        | sí                    | no
        v                       v
   callback afterCommit      registrar ahora
              \               /
               v             v
  seis Counter pre-registrados (3 familias x 2 mercados)
               |
               v
 /actuator/prometheus -> Prometheus -> dashboard existente
```

El componente debe contener los errores de instrumentación. Nunca consulta la base de
datos, no recalcula precios y recibe el `BigDecimal` definitivo. La determinación de
si existe commit pendiente debe usar la sincronización transaccional real, no una
suposición basada en el retorno de un método.

La instrumentación es best effort: los contadores no son persistentes ni sustituyen
auditoría o contabilidad; una falla local de registro puede perder una muestra sin
alterar la compra ya comprometida.

## Integration Points

- `MarketPurchaseServiceImpl`: instrumentar sólo la rama de resultado nuevo que ya
  sea confirmado; verificar que no se instrumenten respuestas recuperadas.
- `MarketP2PPurchaseExecutionServiceImpl`: instrumentar sólo tras la validación de
  `idempotencia.confirmar`; el componente difiere al commit si corresponde.
- No tocar `MarketIdempotencyService*`, auditoría ni persistencias.

### Final implementation decision: observability port

`MarketEconomicMetrics` implements the `MarketEconomicMetricsRecorder` port. The port is
injected into the primary and P2P purchase services, so the market workflows depend on a
small observability contract rather than on the Micrometer component or registry. This
keeps the dependency direction valid, makes the metric sink replaceable at the boundary,
and confines Micrometer, transaction synchronization, counter registration, and
best-effort error isolation to `configuration/observability`.

The primary workflow invokes the port only for a newly confirmed result. The P2P workflow
does so only after idempotency confirmation; when a transaction is active the recorder
registers an `afterCommit` callback. Consequently, replay, rejection, and rollback paths
cannot produce a new economic delta. The recorder receives the final quantity and amount;
it neither recalculates prices nor reads the database.

### G04-D verification record

The complete backend regression completed successfully on 2026-11-30: 1,215 tests,
1,215 passed, zero failed, zero skipped, and `jacocoTestReport` generated. Focused
verification included architecture (21/21), recorder unit tests (5/5), economic metrics
integration tests (6/6), P2P purchase regression tests (11/11), the Prometheus contract,
and sensitive-tag protection. The integration tests cover confirmed deltas, P2P replay,
primary and P2P rollback, and controlled counter failures while preserving the real
recorder and durable business effects.

## Dashboard Design

Mantener los siete paneles actuales en fila/sección **System Monitoring**. Agregar una
segunda sección **Market Economic Intelligence** con estos paneles instantáneos de
rango y un panel temporal:

| Panel | Tipo / unidad | PromQL | Sin actividad / sin datos |
|---|---|---|---|
| Primary Market Purchases | Stat, compras | `sum(increase(devchester_market_purchases_total{market="primary"}[$__range]))` | cero si hay serie y muestras; vacío si falta serie/muestras |
| P2P Market Purchases | Stat, compras | `sum(increase(devchester_market_purchases_total{market="p2p"}[$__range]))` | igual al anterior |
| Total Tokens Traded | Stat, tokens | `sum(increase(devchester_market_tokens_traded_total[$__range]))` | cero sólo con datos válidos sin actividad |
| Total Virtual Trade Volume | Stat, créditos | `sum(increase(devchester_market_trade_volume_total[$__range]))` | cero sólo con datos válidos sin actividad |
| Average Tokens per Purchase | Stat, tokens/compra | `(sum(increase(devchester_market_tokens_traded_total[$__range])) / sum(increase(devchester_market_purchases_total[$__range]))) and (sum(increase(devchester_market_purchases_total[$__range])) > 0)` | vacío si denominador no positivo o ausente |
| Average Credits per Purchase | Stat, créditos/compra | `(sum(increase(devchester_market_trade_volume_total[$__range])) / sum(increase(devchester_market_purchases_total[$__range]))) and (sum(increase(devchester_market_purchases_total[$__range])) > 0)` | vacío si denominador no positivo o ausente |
| Market Share by Purchases | Pie/Bar gauge, porcentaje | `(100 * sum by (market) (increase(devchester_market_purchases_total[$__range])) / scalar(sum(increase(devchester_market_purchases_total[$__range])))) and on() (sum(increase(devchester_market_purchases_total[$__range])) > 0)` | vacío si total no positivo o ausente |
| Purchase Activity by Market | Time series, compras/s | `sum by (market) (rate(devchester_market_purchases_total[$__rate_interval]))` | cero en series presentes sin actividad; no inventar series faltantes |

Los cuatro primeros son consultas instantáneas en Grafana sobre el rango seleccionado.
`increase` y `rate` manejan resets de contador; también extrapolan a los límites del
rango, por lo que un valor fraccional es una estimación válida y no debe ser truncado
en PromQL. El estado `up{job="devchester-backend"}` se conserva como panel técnico y
representa disponibilidad actual, no invalida historia ya recolectada.

### G04-E implementation record

The provisioned dashboard now has two Grafana rows: **System Monitoring** contains the
seven original panels, and **Market Economic Intelligence** contains eight new panels.
The economic aggregate panels use instant Prometheus queries over `$__range`; the activity
panel is a time series using `rate(...[$__rate_interval])`. IDs are unique, the 24-column
grid has no overlap, and Grafana 13.3.2 supports the provisioned `stat`, `piechart`,
`timeseries`, and `row` panel types used here.

No economic query uses `clamp_min` or `or vector(0)`. Aggregate counters show zero only
when Prometheus has valid series with no activity; absent series remain absent. The average
and participation expressions are gated by purchases greater than zero, so they produce no
value when the denominator is zero or unavailable. `increase` and `rate` tolerate counter
resets but extrapolate at the selected range boundaries; values can therefore be fractional
estimates of the interval rather than an accounting total.

## Project Structure

```text
backend/src/main/java/com/devchesterunited/devchesterunitedv2/
├── configuration/observability/MarketEconomicMetrics.java     # nuevo
└── service/impl/market/
    ├── MarketPurchaseServiceImpl.java                         # modificación prevista
    └── MarketP2PPurchaseExecutionServiceImpl.java             # modificación prevista

backend/src/test/java/com/devchesterunited/devchesterunitedv2/
├── unit/observability/MarketEconomicMetricsTest.java          # nuevo
└── integration/observability/MarketEconomicMetricsIntegrationTest.java # nuevo

backend/docker/grafana/dashboards/
└── devchester-united-system-monitoring.json                   # modificación prevista

specs/009-market-economic-intelligence/
├── spec.md
├── plan.md
├── research.md
├── data-model.md
├── quickstart.md
├── contracts/observability-metrics.md
├── tasks.md
└── checklists/requirements.md
```
