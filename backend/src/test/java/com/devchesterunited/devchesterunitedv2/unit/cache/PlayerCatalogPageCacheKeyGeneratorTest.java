package com.devchesterunited.devchesterunitedv2.unit.cache;

import com.devchesterunited.devchesterunitedv2.controller.jugador.dto.FiltroJugadoresDTO;
import com.devchesterunited.devchesterunitedv2.service.cache.PlayerCatalogPageCacheKeyGenerator;
import com.devchesterunited.devchesterunitedv2.service.impl.jugador.JugadorServiceImpl;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlayerCatalogPageCacheKeyGeneratorTest {
    private final PlayerCatalogPageCacheKeyGenerator generator = new PlayerCatalogPageCacheKeyGenerator();

    @Test
    void normalizaLaMismaClaveParaFiltrosEquivalentes() throws NoSuchMethodException {
        Method method = JugadorServiceImpl.class.getMethod("consultar",
                com.devchesterunited.devchesterunitedv2.service.dto.jugador.FiltroJugadoresConsulta.class);
        Object primera = generator.generate(null, method,
                new FiltroJugadoresDTO("  LaLiga ", " Real Madrid ", " Forward ", 1, 20));
        Object segunda = generator.generate(null, method,
                new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 1, 20));

        assertThat(primera).isEqualTo(segunda);
    }

    @Test
    void separaTodosLosParametrosEfectivosDeLaConsulta() throws NoSuchMethodException {
        Method method = JugadorServiceImpl.class.getMethod("consultar",
                com.devchesterunited.devchesterunitedv2.service.dto.jugador.FiltroJugadoresConsulta.class);
        FiltroJugadoresDTO base = new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 1, 20);
        Object keyBase = generator.generate(null, method, base);
        List<FiltroJugadoresDTO> diferentes = List.of(
                new FiltroJugadoresDTO("Premier League", "Real Madrid", "Forward", 1, 20),
                new FiltroJugadoresDTO("LaLiga", "Barcelona", "Forward", 1, 20),
                new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Midfielder", 1, 20),
                new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 2, 20),
                new FiltroJugadoresDTO("LaLiga", "Real Madrid", "Forward", 1, 50));

        assertThat(diferentes).allSatisfy(filtros ->
                assertThat(generator.generate(null, method, filtros)).isNotEqualTo(keyBase));
    }
}
