# Research: Caché local de catálogo

## Spring Cache con Caffeine

**Decisión**: proveedor local Caffeine mediante Spring Cache.

**Rationale**: no requiere red, volumen ni credenciales; el backend ya dispone de Spring AOP.

**Alternativas descartadas**: Redis añade infraestructura innecesaria; una caché manual duplica expiración e invalidación.

## Invalidación total posterior a la confirmación

**Decisión**: invalidar las tres vistas mediante evento.

**Rationale**: catálogo, detalle y ranking dependen de jugadores, equipos, estadísticas, estrategia visible y valoración. Las escrituras son poco frecuentes.

**Alternativa descartada**: `@CacheEvict` en writers internos no protege self-invocation ni establece con claridad el momento posterior al commit.
