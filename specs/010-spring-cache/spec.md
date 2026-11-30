# Feature Specification: Caché local de catálogo de jugadores

**Feature Branch**: `feature/spring-cache`
**Created**: 2026-11-30
**Status**: Implemented

## User Scenarios & Testing

### User Story 1 - Consultar el catálogo eficientemente (Priority: P1)

Como consumidor de la API quiero reutilizar temporalmente consultas iguales del catálogo, detalle y ranking de jugadores sin alterar sus contratos públicos.

**Independent Test**: dos llamadas equivalentes reutilizan el resultado; filtros o paginación distintos generan entradas distintas.

1. **Given** datos persistidos, **When** una consulta equivalente se repite dentro de su vigencia, **Then** se reutiliza una respuesta local.
2. **Given** filtros o paginación diferentes, **When** se consulta el catálogo, **Then** se conserva una entrada independiente.

### User Story 2 - Ver cambios confirmados (Priority: P1)

Como operador quiero que los cambios confirmados de catálogo, estadísticas y valoración no dejen respuestas antiguas reutilizables.

**Independent Test**: poblar una entrada, confirmar una escritura relevante y comprobar que la lectura posterior no usa la entrada previa.

1. **Given** una entrada almacenada, **When** confirma una modificación relevante, **Then** se invalidan las vistas de catálogo después del commit.
2. **Given** un rollback, **When** finaliza la transacción, **Then** no se invalida por el cambio revertido.
3. **Given** una revaluación con persistencias parciales, **When** una operación posterior falla, **Then** no permanece la entrada anterior.

### Edge Cases

- Cotizaciones de mercado, saldos, inventarios, ofertas P2P, autenticación y datos sensibles quedan fuera.
- Una lectura concurrente puede observar datos previos hasta la invalidación; no se promete consistencia estricta.
- Al expirar o alcanzar el límite, la siguiente lectura consulta PostgreSQL.

## Requirements

- **FR-001**: Reutilizar sólo catálogo paginado, detalle y ranking públicos de jugadores.
- **FR-002**: Expirar cada entrada 60 segundos después de escribirla y limitar cada caché a 500 entradas.
- **FR-003**: Distinguir en la clave todos los filtros y parámetros efectivos.
- **FR-004**: No almacenar nulos, secretos, datos personalizados ni datos del mercado transaccional.
- **FR-005**: Invalidar las tres cachés tras confirmación de sincronización, promoción estadística, estrategia visible, bootstrap relevante o revaluación.
- **FR-006**: No modificar endpoints, persistencia, mercado, auditoría, scraping ni idempotencia.
- **FR-007**: Documentar el carácter local por instancia y la ventana de datos obsoletos.

## Success Criteria

- **SC-001**: Las tres consultas públicas reutilizan resultados durante hasta 60 segundos sin alterar su respuesta funcional.
- **SC-002**: Un cambio confirmado del alcance elimina los resultados previos antes de una lectura posterior.
- **SC-003**: Ninguna categoría excluida queda cacheada.
- **SC-004**: Producción y pruebas compilan con dependencias gestionadas por el proyecto.

## Assumptions

- PostgreSQL es la fuente de verdad.
- El despliegue actual usa una instancia; una coordinación distribuida queda fuera de alcance.
- Los DTOs y colecciones devueltos por las consultas son inmutables o no modificables.
