# Quickstart: Validación de Market Economic Intelligence

## Prerrequisitos

- Variables locales requeridas por el backend y el overlay existente.
- Docker, PostgreSQL de pruebas y el stack de observabilidad ya configurados.
- No modificar archivos locales ignorados ni ejecutar comandos Git de escritura.

## Validación automatizada prevista

1. Ejecutar las pruebas unitarias del componente de métricas.
2. Ejecutar la prueba de integración económica: capturar valores previos, confirmar una
   compra primaria y una P2P, y comparar deltas de compras, tokens y créditos.
3. Ejecutar escenarios de rechazo, rollback y replay; los deltas deben ser cero.
4. Ejecutar el contrato `/actuator/prometheus`; deben aparecer las tres familias con
   únicamente `market="primary"` y `market="p2p"`.
5. Ejecutar las regresiones de mercado y observabilidad existentes.

## Validación funcional prevista

1. Levantar el Compose autorizado y su overlay Grafana existente.
2. Con Postman, completar una compra primaria confirmada y una compra P2P confirmada.
3. En Prometheus, consultar las familias documentadas en
   [observability-metrics.md](./contracts/observability-metrics.md).
4. En Grafana, seleccionar un rango que cubra las operaciones y revisar las dos
   secciones del dashboard existente.
5. Repetir una clave de compra ya confirmada y comprobar que no cambia el delta.
6. Confirmar que los siete paneles técnicos siguen presentes y que no se publica ningún
   puerto adicional.

Los valores de intervalo pueden ser fraccionales debido a la extrapolación de PromQL.
La ausencia de una muestra debe permanecer como no disponible, no como cero.

## Evidencia estática G04-E (2026-11-30)

El dashboard aprovisionado conserva sus siete paneles técnicos y añade ocho paneles de
Market Economic Intelligence, separados en dos filas de Grafana. Se validó el JSON,
los 17 identificadores únicos, una cuadrícula sin superposiciones, las tres familias de
métricas del contrato y la compatibilidad declarada con Grafana 13.3.2.

Los seis indicadores agregados son consultas instantáneas para el intervalo seleccionado;
la actividad usa `rate` y `$__rate_interval`. No se emplean `clamp_min` ni `or vector(0)`.
Los promedios y la participación quedan ausentes cuando no hay compras o faltan series.
`increase` y `rate` toleran resets, pero pueden extrapolar y producir estimaciones
fraccionales en los bordes del intervalo de scrape.

No se realizó validación visual o funcional contra un Grafana/Prometheus en ejecución:
esa evidencia pertenece a G04-F.

## Evidencia automatizada G04-D (2026-11-30)

El desarrollador ejecutó la regresión completa del backend con
`./gradlew.bat --no-daemon test jacocoTestReport --console=plain`: 1,215 pruebas
ejecutadas, 1,215 exitosas, cero fallidas y cero omitidas, con `BUILD SUCCESSFUL` y
JaCoCo generado.

- `ArchitectureTest`: 21/21.
- `MarketEconomicMetricsTest`: 5/5.
- `MarketEconomicMetricsIntegrationTest`: 6/6.
- `MarketP2PPurchaseServiceTest`: 11/11.
- Contrato Prometheus y protección de etiquetas sensibles: PASS.

La integración verifica los deltas de una compra nueva, replay P2P sin doble conteo,
rechazo, rollback efectivo primario y P2P, y la continuidad de compras primarias y P2P
ante un fallo local controlado de instrumentación. El rollback se fuerza mediante un
trigger de prueba durante la persistencia, no mediante un rechazo previo. El fallo de
instrumentación se provoca dentro de los `Counter` del registrador real para ejercer su
aislamiento best-effort, sin sustituir el registrador por un mock.

Los contadores son telemetría operativa agregada: no persisten, pueden resetearse y no
sustituyen auditoría, balances ni contabilidad durable.

## Evidencia funcional G04-F (2026-11-30)

La demostración funcional completa se ejecutó contra el entorno de observabilidad
autorizado. La compra primaria y la compra P2P confirmaron correctamente; el script
`scripts/grafana-demo.ps1` verificó los seis contadores económicos y finalizó con
resultado PASS. La compra auxiliar de preparación quedó fuera de la línea base usada
para comparar las dos compras demostradas.

- Regresión backend previamente confirmada: 1.215/1.215 pruebas aprobadas.
- Seis contadores económicos, compra primaria y compra P2P: PASS.
- Ocho paneles económicos funcionales: PASS a nivel de consultas, datos y dashboard
  cargado por Grafana.
- Caída y recuperación del backend, reinicialización de contadores y persistencia
  PostgreSQL: PASS.
- Persistencia observada: 10 transacciones primarias y 2 operaciones P2P.
- Conservación histórica en Prometheus y restricciones de seguridad de observabilidad:
  PASS.

Los contadores siguen siendo telemetría operativa, no un registro contable durable.
Los valores de `increase` y `rate` pueden ser fraccionales o estimados por el intervalo
de scrape y la extrapolación; no se deben interpretar como importes de moneda real.

### Presentación visual pendiente

La API de Grafana confirmó la configuración efectiva de colores, unidades y decimales
del dashboard tras reiniciar exclusivamente Grafana. Sin embargo, el navegador siguió
mostrando una discrepancia visual anterior en algunos paneles (decimales y colores).
Esta observación no se declara PASS y requiere una verificación visual posterior; no
bloquea la evidencia funcional de operaciones, métricas, persistencia ni seguridad.

### Artefactos de demostración

- `scripts/grafana-demo.ps1` y `scripts/README-grafana-demo.md`: validados mediante
  la ejecución funcional completa; generan credenciales sintéticas por ejecución, no
  imprimen JWT ni contraseñas y no reintentan compras ambiguas.
- `postman/Devchester United - Grafana Demo.postman_collection.json`: JSON de colección
  Postman v2.1 válido, sin secretos persistentes y con variables de ejecución. Su flujo
  completo no se revalidó en este cierre por haber sido sustituido operativamente por
  PowerShell; se conserva como artefacto importable, con esa limitación explícita.
