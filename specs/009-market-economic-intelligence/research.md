# Research: Market Economic Intelligence

## Decisiones

### Contadores y convención de nombres

- **Decisión**: usar `Counter` con los nombres lógicos aprobados sin `_total`.
- **Racional**: el registry Prometheus expone contadores con el sufijo `_total`; evita
  un sufijo duplicado y produce los tres nombres contratados.
- **Alternativas descartadas**: añadir `_total` al nombre lógico, `Gauge` alimentado
  por consultas a base de datos y `DistributionSummary`. No representan acumulados de
  eventos confirmados o añaden consultas innecesarias.

### Punto de registro y commit

- **Decisión**: centralizar el registro en `MarketEconomicMetrics`, que difiere el
  incremento hasta `afterCommit` cuando exista sincronización transaccional activa.
- **Racional**: `MarketPurchaseExecutionServiceImpl.ejecutar` (línea 58) y
  `MarketP2PPurchaseExecutionServiceImpl.comprar` (líneas 35 y 44) son transaccionales;
  la presencia de una transacción exterior no se puede deducir sólo por un retorno.
- **Alternativas descartadas**: incrementar antes del commit, publicar una métrica desde
  persistencia y sondear tablas confirmadas. Las dos primeras pueden contabilizar un
  rollback; el sondeo añade carga y desincroniza la observabilidad.

### Puntos de integración

- **Decisión**: integrar en `MarketPurchaseServiceImpl` después de un resultado nuevo
  confirmado y en `MarketP2PPurchaseExecutionServiceImpl` tras validar
  `idempotencia.confirmar`.
- **Racional**: ambos puntos conocen cantidad e importe definitivos y separan las ramas
  de replay. El componente común determina si debe diferir hasta commit.
- **Condición de implementación**: verificar nuevamente proxy, propagación y presencia
  de sincronización transaccional con pruebas de commit/rollback antes de codificar.

### Precisión del importe

- **Decisión**: transportar `BigDecimal` hasta la llamada al componente; convertir al
  tipo numérico de Micrometer sólo en el borde de instrumentación.
- **Racional**: el dominio persiste precios y totales con escala dos; un contador de
  observabilidad acepta muestras numéricas de punto flotante y no sustituye un libro
  contable.

### Disponibilidad versus cero en Grafana

- **Decisión**: no aplicar `or vector(0)` ni `clamp_min(..., 1)` de forma general.
- **Racional**: ambos pueden esconder series ausentes o distorsionar ratios cuando
  `increase()` es fraccional por extrapolación. Los paneles de cantidades dependen de
  muestras de las series pre-registradas; promedios y shares devuelven vacío cuando el
  denominador no es positivo.

### Alcance de infraestructura

- **Decisión**: modificar sólo el dashboard aprovisionado existente; no Compose,
  Prometheus, seguridad, dependencias ni PostgreSQL.
- **Racional**: `application.properties`, `prometheus.yml` y el datasource de Grafana
  ya exponen la ruta requerida. La especificación 008 conserva redes y puertos.

## Evidencia del repositorio

- Dependencias: `backend/build.gradle:26-27`.
- Exposición Actuator: `backend/src/main/resources/application.properties:7-11`.
- Confirmación primaria: `MarketPurchaseExecutionServiceImpl.java:96-110`.
- Confirmación P2P y replay: `MarketP2PPurchaseExecutionServiceImpl.java:51-79`.
- Dashboard de siete paneles: `backend/docker/grafana/dashboards/devchester-united-system-monitoring.json:5-11`.
