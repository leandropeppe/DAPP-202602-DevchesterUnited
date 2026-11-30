package com.devchesterunited.devchesterunitedv2.service.cache;

import com.devchesterunited.devchesterunitedv2.service.dto.jugador.FiltroJugadoresConsulta;

/** Clave inmutable compuesta por los mismos filtros efectivos que usa la consulta. */
public record PlayerCatalogPageCacheKey(String liga, String equipo, String posicion,
                                        Integer pagina, Integer limite) {
    public static PlayerCatalogPageCacheKey from(FiltroJugadoresConsulta filtros) {
        return new PlayerCatalogPageCacheKey(filtros.liga(), filtros.equipo(), filtros.posicion(),
                filtros.pagina(), filtros.limite());
    }
}
