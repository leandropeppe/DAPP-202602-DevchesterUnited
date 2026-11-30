# Evidencia C05.1: revalidación focalizada de regresiones

**Fecha**: 2026-11-30
**Fuente de evidencia**: ejecución manual desde PowerShell de IntelliJ e informes XML de Gradle.
**Resultado**: `BUILD SUCCESSFUL` en 6m 7s. JaCoCo generó su informe.

## Antecedente

La ejecución integral anterior terminó con `BUILD FAILED` en 29m 9s: 1215 pruebas ejecutadas, 1213 aprobadas y 2 fallidas.

- `JugadorE2ETest.responde200ConEsquemaCompletoYDefaults()` devolvió un valor de equipo cacheado de un fixture SQL previo.
- `MarketSaleConcurrencyIntegrationTest.ejecutaVentasConcurrentesConEstadoContableAcumulativo()` observó una excepción `STALE_REQUEST` durante dos ventas concurrentes con la misma clave de idempotencia.

## Corrección validada

`JugadorE2ETest` limpia `playerCatalogPages`, `playerDetails` y `playerRankings` después de reconstruir su catálogo mediante SQL directo. La limpieza evita que una respuesta en memoria sobreviva al rollback de la base de datos de una prueba previa y contamine el siguiente fixture.

La revalidación focalizada confirmó:

| Clase | Resultado |
|---|---:|
| `JugadorE2ETest` | 26/26 PASS |
| `MarketSaleConcurrencyIntegrationTest` | 1/1 PASS |
| **Total** | **27/27 PASS; 0 fallos, 0 errores, 0 omitidas** |

Por tanto, la corrección del fixture de `JugadorE2ETest` queda validada. Las assertions funcionales existentes se conservaron.

## Concurrencia de mercado

La revalidación focalizada no reprodujo el fallo de `MarketSaleConcurrencyIntegrationTest`. Esto confirma el comportamiento esperado en esta ejecución, pero no demuestra que la condición de carrera esté resuelta.

La investigación pendiente es la interacción entre el replay no propietario en estado `PROCESSING` y la reacquisición del advisory lock por el propietario de la ejecución. No se modificaron idempotencia, servicios de mercado ni assertions de concurrencia.

## Alcance de validación

Esta evidencia es focalizada y posterior al fallo integral; no reemplaza la validación integral definitiva. La suite completa y la cobertura final quedan pendientes de CI.
