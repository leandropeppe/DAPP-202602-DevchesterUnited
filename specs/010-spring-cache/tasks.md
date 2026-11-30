# Tasks: Caché local de catálogo de jugadores

## Setup

- [X] T001 Agregar dependencias gestionadas en `backend/build.gradle`.
- [X] T002 Crear configuración Caffeine en `backend/src/main/java/com/devchesterunited/devchesterunitedv2/configuration/cache/PlayerCatalogCacheConfiguration.java`.

## Foundation

- [X] T003 Crear clave, evento, publicador y listener en `backend/src/main/java/com/devchesterunited/devchesterunitedv2/{configuration,service}/`.

## User Story 1

- [X] T004 [US1] Cachear las tres consultas en `backend/src/main/java/com/devchesterunited/devchesterunitedv2/service/impl/jugador/JugadorServiceImpl.java`.

## User Story 2

- [X] T005 [US2] Invalidar después de escritores relevantes en `backend/src/main/java/com/devchesterunited/devchesterunitedv2/configuration/cache/PlayerCatalogCacheInvalidationAspect.java`.

## Validation

- [X] T006 Compilar producción y pruebas con `backend/gradlew.bat`.
- [X] T007 Agregar y ejecutar pruebas focalizadas de caché, claves e invalidación en `backend/src/test/java/com/devchesterunited/devchesterunitedv2/{unit,integration}/cache/`.
- [X] T008 Ejecutar `ArchitectureTest` junto con las pruebas focalizadas de caché.

## Evidencia C04

- [X] C04 validado manualmente mediante Gradle: 33 pruebas aprobadas, 0 fallos, 0 errores y 0 omitidas. El detalle de alcance y limitaciones está en [evidence-c04.md](./evidence-c04.md).

## Preparación C05

- [ ] Definir el alcance de C05 a partir de las limitaciones end-to-end registradas en la evidencia C04; no se infiere ni implementa trabajo adicional sin esa definición.

## C05.1 — Revalidación focalizada de regresiones

- [X] Corregir el aislamiento del fixture SQL de `JugadorE2ETest` y revalidar focalizadamente `JugadorE2ETest` y `MarketSaleConcurrencyIntegrationTest`. Evidencia: [evidence-c05.1.md](./evidence-c05.1.md).
- [ ] Investigar la posible carrera de idempotencia observada en la regresión integral anterior; la revalidación focalizada no la reprodujo y no constituye su resolución.
