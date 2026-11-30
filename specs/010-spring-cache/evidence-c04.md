# Evidencia C04: pruebas focalizadas de Spring Cache + Caffeine

**Fecha**: 2026-11-30
**Fuente de evidencia**: ejecución manual de Gradle desde PowerShell de IntelliJ e informes XML generados por Gradle.
**Resultado**: 33 aprobadas, 0 fallos, 0 errores y 0 omitidas.

| Clase | Aprobadas | Evidencia principal |
|---|---:|---|
| `ArchitectureTest` | 21/21 | No se detectaron dependencias arquitectónicas prohibidas, ciclos ni incumplimientos de las reglas existentes. |
| `PlayerCatalogCacheIntegrationTest` | 4/4 | Proxy Spring, hit/miss, independencia de entradas y exposición de la colección del catálogo. |
| `PlayerCatalogCacheInvalidationIntegrationTest` | 5/5 | Post-commit, rollback, fallback de revaluación, orden declarado y alcance de pointcuts. |
| `PlayerCatalogCacheConfigurationTest` | 1/1 | Políticas Caffeine de las tres cachés. |
| `PlayerCatalogPageCacheKeyGeneratorTest` | 2/2 | Normalización y separación de claves de páginas. |

## Escenarios demostrados

### Hit y miss

`PlayerCatalogCacheIntegrationTest.primeraConsultaEsMissYLaSegundaEquivalenteEsHitMedianteElProxySpring` invoca el bean `JugadorService` administrado por Spring y comprueba que es un proxy AOP. Dos filtros equivalentes producen un único acceso a `JugadorRepository.contar` y `JugadorRepository.buscar`; la segunda respuesta es la instancia cacheada. Esto demuestra el miss inicial y el hit posterior para el catálogo paginado.

`detallesYRankingsMantienenEntradasIndependientes` comprueba un único acceso por identificador de detalle y por límite de ranking repetido, y accesos independientes para identificadores y límites distintos.

### Claves

`PlayerCatalogPageCacheKeyGeneratorTest.normalizaLaMismaClaveParaFiltrosEquivalentes` comprueba la normalización de espacios de liga, equipo y posición.

`separaTodosLosParametrosEfectivosDeLaConsulta` comprueba que cambian la clave la liga, el equipo, la posición, la página y el límite. La prueba de integración `filtrosDiferentesUsanEntradasIndependientes` confirma seis accesos al repositorio para seis variantes no equivalentes. Detalle usa el identificador público y ranking el límite, verificados como entradas independientes en la prueba anterior.

### Configuración Caffeine

`PlayerCatalogCacheConfigurationTest.configuraExpiracionLimiteYRechazoDeNulosEnLasTresCaches` inspecciona las políticas nativas Caffeine de `playerCatalogPages`, `playerDetails` y `playerRankings`:

- expiración de 60 segundos desde escritura;
- máximo configurado de 500 entradas;
- `allowNullValues = false` y rechazo de una inserción nula.

La verificación es determinista y no espera 60 segundos. Confirma la configuración, no una expiración observada tras avanzar un reloj/ticker controlado ni la expulsión efectiva al insertar 501 entradas.

### Invalidación post-commit y rollback

`invalidaLasTresCachesSoloDespuesDelCommit` llena las tres cachés, publica la invalidación dentro de una `TransactionTemplate`, comprueba que permanecen presentes durante la transacción y que quedan vacías después del commit.

`rollbackNoEjecutaFallbackNiInvalidaCaches` provoca rollback después de publicar el evento y comprueba que las tres cachés conservan su valor. La prueba verifica que `fallbackExecution = true` no ejecuta al listener mientras existe una transacción que finalmente revierte.

`aspectoSeEjecutaDentroDelInterceptorTransaccional` comprueba la configuración de orden: el asesor transaccional tiene `LOWEST_PRECEDENCE - 1` y el aspecto `LOWEST_PRECEDENCE`. Con ello, el aspecto publica el evento dentro de la transacción y el listener `AFTER_COMMIT` decide la invalidación final.

### Escritores y revaluación parcial

`pointcutsCubrenSoloLosEscritoresDefinidos` valida los pointcuts contra los métodos reales de sincronización de catálogo, promoción de estadísticas, cambio de estrategia visible, bootstrap de estrategias y revaluación manual/semanal. También verifica que `JugadorServiceImpl.consultar` no queda interceptado.

`fallbackInvalidaRevaluacionesConPersistenciasParcialesYaConfirmadas` llama la advice de revaluación sin transacción activa y confirma que limpia las tres cachés. Esto representa el mecanismo de fallback para escrituras parciales ya confirmadas si una operación posterior falla.

## Alcance no demostrado por C04

- No hay prueba end-to-end que ejecute cada escritor real a través del proxy AOP contra persistencia y fuerce su rollback; la cobertura de escritores es por expresión de pointcut y listener transaccional.
- La revaluación parcial no simula escrituras reales confirmadas seguidas de un fallo posterior; demuestra el comportamiento del fallback cuando no hay transacción envolvente.
- No se avanza un reloj/ticker controlado ni se prueba la expulsión real por capacidad. La configuración de 60 segundos y 500 entradas sí está inspeccionada.
- Solo se verifica que la lista del resultado de catálogo sea inmodificable. No hay prueba específica de inmutabilidad profunda de todos los DTO cacheados ni de aislamiento frente a mutaciones personalizadas.
- Caffeine es local por proceso: estas pruebas no cubren coherencia entre instancias ni eliminan la ventana de obsolescencia entre lectura e invalidación.

## Preparación C05

C05 debe definirse antes de implementarse. Si su alcance incluye ampliar garantías, los candidatos pendientes son: pruebas end-to-end de los escritores transaccionales, simulación de persistencia parcial real, ticker controlado para expiración/capacidad e inmutabilidad profunda de resultados cacheados.
