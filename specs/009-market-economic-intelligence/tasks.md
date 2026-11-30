# Tasks: Market Economic Intelligence

**Input**: Documentos de `specs/009-market-economic-intelligence/`.

**Regla de estado**: G04-A a G04-E están finalizados. G04-F cuenta con validación
funcional documentada; permanece una comprobación visual de navegador pendiente y no
declarada PASS. G04-G no se ha iniciado; Git continúa siendo manual.

## Criterios por bloque

| Bloque | Condición de finalización |
|---|---|
| G04-A | Diagnóstico técnico entregado. |
| G04-B | Los ocho artefactos SDD existen, son coherentes y no modifican features previas. |
| G04-C | Componente y ambos puntos de integración implementados, sin alterar idempotencia. |
| G04-D | Finalizado: pruebas nuevas y regresiones relevantes pasan con commits/rollbacks efectivos. |
| G04-E | Finalizado: dashboard único conserva siete paneles y añade ocho con PromQL validado estáticamente. |
| G04-F | Postman, Prometheus y Grafana validan el flujo con infraestructura existente. |
| G04-G | Revisión, Git manual, CI y SonarCloud concluyen sin regresiones o hallazgos críticos. |

## G04-A: Diagnóstico técnico — finalizado

- [x] T001 Documentar el diagnóstico técnico de mercados, Actuator, Prometheus y Grafana.

## G04-B: Especificación y planificación SDD

- [x] T002 Crear y revisar `specs/009-market-economic-intelligence/spec.md`.
- [x] T003 [P] Crear `specs/009-market-economic-intelligence/research.md` y `data-model.md`.
- [x] T004 [P] Crear `specs/009-market-economic-intelligence/contracts/observability-metrics.md` y `quickstart.md`.
- [x] T005 Crear `specs/009-market-economic-intelligence/plan.md`, `tasks.md` y `checklists/requirements.md`.

## G04-C: Implementación de métricas

**Goal**: Exponer seis contadores de baja cardinalidad sólo tras commit efectivo.

**Independent Test**: Una compra nueva por mercado produce exactamente los tres deltas;
replay, rechazo y rollback no producen ninguno.

- [x] T006 [US1] Crear `backend/src/main/java/com/devchesterunited/devchesterunitedv2/configuration/observability/MarketEconomicMetrics.java` con seis contadores pre-registrados y aislamiento de errores.
- [x] T007 [US1] Integrar la rama de compra primaria nueva confirmada en `backend/src/main/java/com/devchesterunited/devchesterunitedv2/service/impl/market/MarketPurchaseServiceImpl.java`.
- [x] T008 [US1] Integrar la rama P2P nueva confirmada en `backend/src/main/java/com/devchesterunited/devchesterunitedv2/service/impl/market/MarketP2PPurchaseExecutionServiceImpl.java` con diferimiento a commit efectivo.
- [x] T009 [US2] Revisar constructores y métodos modificados contra el límite de seis parámetros y documentar cualquier decisión de delegación en `specs/009-market-economic-intelligence/plan.md` si fuera necesaria.

## G04-D: Pruebas automatizadas

**Goal**: Demostrar semántica, aislamiento y contrato sin asumir contadores globales en cero.

- [x] T010 [P] [US1] Crear `backend/src/test/java/com/devchesterunited/devchesterunitedv2/unit/observability/MarketEconomicMetricsTest.java` para registro inicial, mercado, cantidad, importe y fallo aislado.
- [x] T011 [US1] Crear `backend/src/test/java/com/devchesterunited/devchesterunitedv2/integration/observability/MarketEconomicMetricsIntegrationTest.java` para deltas primario/P2P tras commit efectivo.
- [x] T012 [US2] Crear escenarios de rechazo y rollback en `backend/src/test/java/com/devchesterunited/devchesterunitedv2/integration/observability/MarketEconomicMetricsIntegrationTest.java`, reutilizando fixtures y ejecutando sin modificar las pruebas existentes de persistencia.
- [x] T013 [US2] Crear `backend/src/test/java/com/devchesterunited/devchesterunitedv2/integration/observability/MarketEconomicMetricsPrometheusContractTest.java` para familias, etiquetas y Actuator, conservando sin cambios los contratos existentes.
- [x] T014 [US2] Ejecutar regresiones focalizadas de mercado, observabilidad y seguridad; registrar resultados en `specs/009-market-economic-intelligence/quickstart.md`.

## G04-E: Ampliación del dashboard Grafana

**Goal**: Entregar ocho indicadores económicos sin alterar los siete técnicos.

- [x] T015 [US3] Modificar `backend/docker/grafana/dashboards/devchester-united-system-monitoring.json` para añadir las dos secciones y conservar IDs/consultas de los siete paneles existentes.
- [x] T016 [US3] Validar JSON y las ocho expresiones de `specs/009-market-economic-intelligence/plan.md`, incluidos reset, no actividad, falta de muestras, indisponibilidad y división por cero.

## G04-F: Validación funcional

- [x] T017 [US3] Ejecutar la demostración funcional con el flujo PowerShell, Prometheus y Grafana usando el Compose existente; el script completo, las compras primaria/P2P y los seis contadores finalizaron PASS.
- [x] T018 [US3] Documentar en `quickstart.md` evidencia de compras, persistencia, reinicialización, recuperación, conservación histórica y seguridad. La discrepancia visual del navegador queda registrada como pendiente no PASS.

## G04-G: Revisión final, Git, CI y SonarCloud

- [ ] T019 Revisar alcance, etiquetas, secretos, dependencias, puertos, redes y cambios fuera de la feature.
- [ ] T020 Ejecutar validaciones de build, pruebas y SonarCloud conforme a la Constitution; documentar resultados en `specs/009-market-economic-intelligence/quickstart.md`.
- [ ] T021 Entregar al desarrollador el resumen de cambios y permitir que realice manualmente stage, commit, push y operaciones Git.

## Dependencies & Execution Order

`G04-B -> G04-C -> G04-D -> G04-E -> G04-F -> G04-G`.

T006 bloquea T007/T008. T007/T008 bloquean las pruebas de delta. T010 puede avanzar en
paralelo con la integración una vez definido el contrato. G04-E depende de que las
métricas y sus nombres estén implementados; G04-F depende de G04-D y G04-E.

## MVP

El MVP es G04-C + G04-D: seis contadores correctos, expuestos y protegidos frente a
rollback/replay. Grafana y validación manual se realizan después sin abrir infraestructura
nueva.
