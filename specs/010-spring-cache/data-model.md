# Modelo de datos: Caché local de catálogo

No hay entidades ni migraciones nuevas.

| Elemento | Campos | Propósito |
|---|---|---|
| `PlayerCatalogPageCacheKey` | liga, equipo, posición, página, límite | Identifica una página pública. |
| `PlayerCatalogChangedEvent` | Sin carga | Señala posible obsolescencia de las tres vistas. |
| Entrada Caffeine | DTO de consulta | Sólo memoria local; expira en 60 segundos. |
