package com.devchesterunited.devchesterunitedv2.integration.cache;

import com.devchesterunited.devchesterunitedv2.configuration.cache.PlayerCatalogCacheConfiguration;
import com.devchesterunited.devchesterunitedv2.controller.jugador.dto.FiltroJugadoresDTO;
import com.devchesterunited.devchesterunitedv2.persistence.estadisticas.repository.EstadisticasJugadorRepository;
import com.devchesterunited.devchesterunitedv2.persistence.jugador.projection.JugadorCatalogoProjection;
import com.devchesterunited.devchesterunitedv2.persistence.jugador.repository.JugadorRepository;
import com.devchesterunited.devchesterunitedv2.service.cache.PlayerCatalogPageCacheKeyGenerator;
import com.devchesterunited.devchesterunitedv2.service.dto.jugador.JugadoresResultado;
import com.devchesterunited.devchesterunitedv2.service.impl.jugador.JugadorServiceImpl;
import com.devchesterunited.devchesterunitedv2.service.interfaces.jugador.JugadorService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@SpringJUnitConfig(classes = {PlayerCatalogCacheConfiguration.class, PlayerCatalogCacheIntegrationTest.TestConfiguration.class})
class PlayerCatalogCacheIntegrationTest {
    private static final UUID PRIMER_JUGADOR = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID SEGUNDO_JUGADOR = UUID.fromString("00000000-0000-0000-0000-000000000002");

    @Autowired JugadorService servicio;
    @Autowired JugadorRepository jugadores;
    @Autowired EstadisticasJugadorRepository estadisticas;
    @Autowired CacheManager cacheManager;

    @BeforeEach
    void limpiarCaches() {
        reset(jugadores, estadisticas);
        List.of("playerCatalogPages", "playerDetails", "playerRankings").forEach(nombre ->
                cacheManager.getCache(nombre).clear());
    }

    @Test
    void primeraConsultaEsMissYLaSegundaEquivalenteEsHitMedianteElProxySpring() {
        JugadorCatalogoProjection jugador = projection(PRIMER_JUGADOR);
        when(jugadores.contar("LaLiga", "Real Madrid", "Forward")).thenReturn(1L);
        when(jugadores.buscar("LaLiga", "Real Madrid", "Forward", 0, 20))
                .thenReturn(List.of(jugador));
        FiltroJugadoresDTO filtros = new FiltroJugadoresDTO(" LaLiga ", " Real Madrid ", " Forward ", 1, 20);

        JugadoresResultado primera = servicio.consultar(filtros);
        JugadoresResultado segunda = servicio.consultar(
                new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 1, 20));

        assertThat(AopUtils.isAopProxy(servicio)).isTrue();
        assertThat(segunda).isSameAs(primera);
        verify(jugadores, times(1)).contar("LaLiga", "Real Madrid", "Forward");
        verify(jugadores, times(1)).buscar("LaLiga", "Real Madrid", "Forward", 0, 20);
    }

    @Test
    void filtrosDiferentesUsanEntradasIndependientes() {
        when(jugadores.contar(any(), any(), any())).thenReturn(0L);

        servicio.consultar(new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 1, 20));
        servicio.consultar(new FiltroJugadoresDTO("Premier League", "Real Madrid", "Forward", 1, 20));
        servicio.consultar(new FiltroJugadoresDTO("LaLiga", "Barcelona", "Forward", 1, 20));
        servicio.consultar(new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Midfielder", 1, 20));
        servicio.consultar(new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 2, 20));
        servicio.consultar(new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 1, 50));

        verify(jugadores, times(6)).contar(any(), any(), any());
    }

    @Test
    void detallesYRankingsMantienenEntradasIndependientes() {
        JugadorCatalogoProjection primerJugador = projection(PRIMER_JUGADOR);
        JugadorCatalogoProjection segundoJugador = projection(SEGUNDO_JUGADOR);
        when(jugadores.buscarActivoPorId(PRIMER_JUGADOR)).thenReturn(Optional.of(primerJugador));
        when(jugadores.buscarActivoPorId(SEGUNDO_JUGADOR)).thenReturn(Optional.of(segundoJugador));
        when(estadisticas.findByJugadorId(any())).thenReturn(Optional.empty());
        when(jugadores.buscarRanking(anyInt())).thenReturn(List.of(primerJugador));

        servicio.consultarDetalle("ply_" + PRIMER_JUGADOR);
        servicio.consultarDetalle("ply_" + PRIMER_JUGADOR);
        servicio.consultarDetalle("ply_" + SEGUNDO_JUGADOR);
        servicio.consultarRanking(10);
        servicio.consultarRanking(10);
        servicio.consultarRanking(20);

        verify(jugadores, times(1)).buscarActivoPorId(PRIMER_JUGADOR);
        verify(jugadores, times(1)).buscarActivoPorId(SEGUNDO_JUGADOR);
        verify(jugadores, times(1)).buscarRanking(10);
        verify(jugadores, times(1)).buscarRanking(20);
    }

    @Test
    void resultadoCacheadoNoExponeColeccionesMutables() {
        JugadorCatalogoProjection jugador = projection(PRIMER_JUGADOR);
        when(jugadores.contar(null, null, null)).thenReturn(1L);
        when(jugadores.buscar(null, null, null, 0, 20)).thenReturn(List.of(jugador));

        JugadoresResultado resultado = servicio.consultar(new FiltroJugadoresDTO(null, null, null, 1, 20));

        assertThat(resultado.jugadores()).isUnmodifiable();
    }

    private static JugadorCatalogoProjection projection(UUID id) {
        JugadorCatalogoProjection projection = mock(JugadorCatalogoProjection.class);
        when(projection.getId()).thenReturn(id);
        when(projection.getNombre()).thenReturn("Jugador " + id);
        when(projection.getLiga()).thenReturn("LaLiga");
        when(projection.getEquipo()).thenReturn("Equipo");
        when(projection.getPosicion()).thenReturn("Forward");
        return projection;
    }

    @Configuration(proxyBeanMethods = false)
    static class TestConfiguration {
        @Bean JugadorRepository jugadorRepository() { return mock(JugadorRepository.class); }
        @Bean EstadisticasJugadorRepository estadisticasJugadorRepository() {
            return mock(EstadisticasJugadorRepository.class);
        }
        @Bean PlayerCatalogPageCacheKeyGenerator playerCatalogPageCacheKeyGenerator() {
            return new PlayerCatalogPageCacheKeyGenerator();
        }
        @Bean PlatformTransactionManager transactionManager() { return new TestTransactionManager(); }
        @Bean JugadorService jugadorService(JugadorRepository jugadores,
                EstadisticasJugadorRepository estadisticas) {
            return new JugadorServiceImpl(jugadores, estadisticas);
        }
    }

    static class TestTransactionManager extends AbstractPlatformTransactionManager {
        @Override protected Object doGetTransaction() { return new Object(); }
        @Override protected void doBegin(Object transaction, TransactionDefinition definition) { }
        @Override protected void doCommit(DefaultTransactionStatus status) { }
        @Override protected void doRollback(DefaultTransactionStatus status) { }
    }
}
