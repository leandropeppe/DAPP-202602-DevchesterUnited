# Feature Specification: Market Economic Intelligence

**Feature Branch**: `feature/market-economic-intelligence`
**Created**: 2026-11-29
**Status**: G04-E completed; G04-F through G04-G pending.

## Context

Devchester United ya expone métricas técnicas y un dashboard de System Monitoring. Esta
feature incorpora indicadores agregados sobre compras confirmadas en los mercados
primario y P2P. Complementa, sin reabrir, `specs/007-actuator-prometheus` y
`specs/008-grafana`.

## User Scenarios & Testing

### User Story 1 - Medir compras económicas confirmadas (Priority: P1)

Como responsable de operación, quiero conocer compras, tokens negociados y créditos
virtuales transados por mercado, para entender la actividad económica agregada.

**Independent Test**: Tras una compra primaria nueva confirmada y una P2P nueva
confirmada, las tres familias reflejan exactamente sus respectivos deltas bajo el
mercado correcto; una repetición idempotente no añade otro delta.

**Acceptance Scenarios**:

1. **Given** una compra primaria nueva queda confirmada y comprometida, **When** se
   consulta la telemetría, **Then** `primary` aumenta una compra, su cantidad de
   tokens y su importe definitivo en créditos virtuales.
2. **Given** una compra P2P nueva queda confirmada y comprometida, **When** se
   consulta la telemetría, **Then** `p2p` aumenta las mismas tres medidas con los
   valores definitivos de esa operación.
3. **Given** una solicitud devuelve un resultado ya confirmado, **When** se vuelve a
   solicitar, **Then** las medidas no se incrementan otra vez.

### User Story 2 - Preservar consistencia y seguridad (Priority: P1)

Como responsable técnico, quiero que la observabilidad no contabilice operaciones no
comprometidas ni comprometa el flujo de compra o datos sensibles.

**Independent Test**: Rechazos y rollbacks conservan el delta en cero; un fallo
simulado de instrumentación no cambia el resultado de una compra confirmada.

**Acceptance Scenarios**:

1. **Given** una operación es rechazada, **When** termina, **Then** ningún contador
   de negocio se incrementa.
2. **Given** una operación se revierte, **When** finaliza el rollback, **Then**
   ningún contador se incrementa.
3. **Given** la instrumentación falla después de un commit, **When** se entrega el
   resultado, **Then** la compra continúa confirmada y la falla no se propaga.
4. **Given** se expone una muestra, **When** se inspeccionan sus etiquetas, **Then**
   sólo contiene `market` con `primary` o `p2p`.

### User Story 3 - Analizar el mercado en el dashboard existente (Priority: P2)

Como responsable de operación, quiero analizar indicadores económicos en el dashboard
existente dentro del intervalo elegido, sin perder las métricas técnicas actuales.

**Independent Test**: El dashboard conserva sus siete paneles técnicos y ofrece ocho
paneles económicos con consultas que distinguen no actividad de falta de muestras.

**Acceptance Scenarios**:

1. **Given** hay muestras en el intervalo sin operaciones, **When** se consultan
   cantidades o volumen, **Then** se muestra cero; promedios y participación se
   muestran no disponibles si no hubo compras.
2. **Given** faltan muestras suficientes o el backend no está disponible, **When** se
   consulta un indicador económico, **Then** no se presenta un cero ficticio.
3. **Given** se selecciona un intervalo, **When** se mira el dashboard, **Then** los
   agregados corresponden a ese intervalo y la actividad temporal separa mercados.

### Edge Cases

- Reinicios del proceso reinician los contadores de memoria; las consultas temporales
  deben tolerar resets.
- `increase()` puede extrapolar y devolver fracciones: los paneles deben etiquetar los
  agregados como estimaciones de intervalo cuando corresponda, sin redondear la
  consulta de forma que invente actividad.
- La ausencia de series no equivale a cero: puede significar falta de scrape,
  aplicación inactiva o backend caído.
- El importe se conserva como decimal del dominio hasta el límite de observabilidad;
  la muestra agregada no constituye un libro contable exacto.

## Requirements

### Functional Requirements

- **FR-001**: El sistema DEBE registrar tres familias acumulativas para compras nuevas
  confirmadas: compras, tokens negociados y volumen de créditos virtuales.
- **FR-002**: Los nombres lógicos DEBEN ser `devchester.market.purchases`,
  `devchester.market.tokens.traded` y `devchester.market.trade.volume`; la exposición
  DEBE producir respectivamente los nombres Prometheus terminados en `_total` definidos
  en el contrato.
- **FR-003**: Cada familia DEBE registrar inicialmente las dos series de cardinalidad
  fija `market="primary"` y `market="p2p"`.
- **FR-004**: Los valores DEBEN provenir de la cantidad y el importe definitivo de la
  operación confirmada, sin recalcular precios ni reglas económicas.
- **FR-005**: Los incrementos DEBEN ocurrir sólo después del commit efectivo de la
  compra; rechazos, rollbacks y resultados reutilizados no DEBEN incrementarlos.
- **FR-006**: Un fallo de instrumentación NO DEBE alterar el resultado funcional, la
  transacción ni la idempotencia de una compra.
- **FR-007**: El dashboard existente DEBE conservar los siete paneles de System
  Monitoring y añadir una sección Market Economic Intelligence de ocho paneles.
- **FR-008**: Los promedios y la participación DEBEN calcularse con PromQL; no se
  incorporará lógica derivada equivalente en la aplicación.
- **FR-009**: Las consultas DEBEN distinguir cero por inactividad con muestras
  disponibles de ausencia de datos, backend no disponible o división por cero.
- **FR-010**: No se DEBEN exponer etiquetas dinámicas ni identificadores de usuario,
  jugador, transacción, cotización, clave de idempotencia o balance.
- **FR-011**: La feature NO DEBE crear endpoints, migraciones, dependencias, puertos,
  redes, dashboards adicionales ni consultas periódicas a la base de datos.

### Non-Functional Requirements

- **NFR-001**: La instrumentación debe ser local, de baja cardinalidad y no realizar
  I/O de red ni base de datos durante una compra.
- **NFR-002**: Los cambios respetarán máximo seis parámetros por método o constructor;
  si una integración existente lo impide, el plan debe rediseñarla dentro del alcance.
- **NFR-003**: La observabilidad es agregada: no es auditoría ni contabilidad durable.
- **NFR-004**: Se reutilizará la superficie de Actuator, Prometheus y Grafana existente
  sin cambiar su frontera de seguridad.

### Key Entities

- **Compra económica confirmada**: operación nueva, primaria o P2P, cuyo resultado e
  importe definitivo ya están comprometidos.
- **Serie económica de mercado**: contador acumulativo identificado únicamente por el
  tipo de mercado.
- **Indicador de intervalo**: valor calculado en PromQL sobre las muestras del rango
  seleccionado, que puede ser no disponible si faltan datos.

## Success Criteria

- **SC-001**: Las seis series esperadas están disponibles al iniciar el backend, sin
  requerir una compra previa.
- **SC-002**: En pruebas con compras confirmadas, cada delta de compras, tokens e
  importe coincide con el resultado definitivo de la operación y su mercado.
- **SC-003**: En pruebas de rechazo, rollback y replay, el 100% de los deltas de las
  tres familias es cero.
- **SC-004**: El dashboard aprovisionado conserva siete paneles técnicos y añade ocho
  económicos, sin cambiar infraestructura ni crear otro dashboard.
- **SC-005**: Ninguna muestra de las familias económicas contiene una etiqueta fuera de
  `market` ni valores sensibles.

## G04-D completion evidence

The final automated regression executed 1,215 tests successfully, with no failures or
skips, and generated the JaCoCo report. The focused suites passed as follows:
`ArchitectureTest` 21/21, `MarketEconomicMetricsTest` 5/5,
`MarketEconomicMetricsIntegrationTest` 6/6, and
`MarketP2PPurchaseServiceTest` 11/11. The Prometheus contract and sensitive-tag
protection tests also passed.

The integration evidence proves that a new confirmed primary or P2P purchase contributes
one economic delta only after its effective commit. Replays return the durable result
without an additional delta. Rejections and forced effective rollbacks leave all three
counters unchanged for the affected market and leave the other market unchanged. The
instrumentation-failure scenarios retain the real recorder, force a local counter failure,
and prove that the confirmed business transaction and its economic effects remain durable.

These counters are operational telemetry only. They are in-memory, process-local,
best-effort aggregates and may reset on restart or lose an individual sample if the local
instrumentation fails. They are not an audit trail, a durable ledger, or an authoritative
source for balances or accounting reconciliation.

## Assumptions

- La infraestructura definida por las especificaciones 007 y 008 continúa disponible.
- Los créditos virtuales no representan moneda legal; su visualización no exige
  garantías de exactitud contable persistente.
- El dashboard se consume con Prometheus que conserva muestras históricas conforme a
  la retención existente.
- Esta especificación amplía el alcance del límite de siete paneles de la 008, pero no
  modifica esa especificación ni su infraestructura.
