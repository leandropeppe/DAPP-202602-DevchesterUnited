# Implementation Plan: Caché local de catálogo de jugadores

**Branch**: `feature/spring-cache` | **Date**: 2026-11-30 | **Spec**: [spec.md](./spec.md)

## Summary

Se agrega caché local para catálogo paginado, detalle y ranking. Las modificaciones relevantes emiten un evento; el listener limpia las tres cachés después de commit o, para la revaluación sin transacción global, al finalizar una operación cuyas escrituras parciales ya fueron confirmadas.

## Technical Context

**Language/Version**: Java 21 y Spring Boot 3.5.16.
**Dependencies**: Spring Cache y Caffeine, gestionadas por Spring Boot.
**Storage**: memoria por proceso; no se modifica PostgreSQL.
**Testing**: JUnit 5, Spring Boot Test y Testcontainers existentes.
**Constraints**: 60 segundos desde escritura, 500 entradas por caché, sin nulos, Redis ni cambios de contrato.

## Constitution Check

PASS. La infraestructura se ubica en `configuration`; los servicios no dependen de ese paquete. No se modifican dominio, endpoints, persistencia, scraping ni lógica de mercado.

## Decisions

- Cachés: `playerCatalogPages`, `playerDetails`, `playerRankings`.
- Página: clave inmutable con liga, equipo, posición, página y límite tal como los consume el repositorio.
- Detalle: identificador público; ranking: límite.
- Las escrituras son poco frecuentes: limpiar las tres cachés evita omisiones entre vistas afectadas.
- `@TransactionalEventListener(AFTER_COMMIT, fallbackExecution = true)` reutiliza el patrón existente y cubre persistencias parciales ya confirmadas.
- Caffeine no coordina instancias distintas; puede existir una ventana de obsolescencia durante concurrencia.

## Project Structure

```text
backend/src/main/java/com/devchesterunited/devchesterunitedv2/
├── configuration/cache/
└── service/{cache,event,impl/cache,impl/jugador}/
specs/010-spring-cache/
```

## Validation

La evidencia focalizada de C04 se encuentra en [evidence-c04.md](./evidence-c04.md); distingue los escenarios demostrados de los que requieren validación end-to-end posterior.

La revalidación de regresiones C05.1 está documentada en [evidence-c05.1.md](./evidence-c05.1.md). No sustituye la futura ejecución integral de CI.

Ejecutar `./gradlew.bat --no-daemon compileJava compileTestJava --console=plain`. La validación funcional posterior debe cubrir hit, claves separadas, invalidación post-commit, rollback y revaluación parcial.
