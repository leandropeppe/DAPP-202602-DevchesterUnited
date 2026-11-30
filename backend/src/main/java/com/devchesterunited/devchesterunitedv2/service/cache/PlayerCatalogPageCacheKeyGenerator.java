package com.devchesterunited.devchesterunitedv2.service.cache;

import com.devchesterunited.devchesterunitedv2.service.dto.jugador.FiltroJugadoresConsulta;
import org.springframework.cache.interceptor.KeyGenerator;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;

@Component("playerCatalogPageCacheKeyGenerator")
public class PlayerCatalogPageCacheKeyGenerator implements KeyGenerator {
    @Override
    public Object generate(Object target, Method method, Object... params) {
        if (params.length != 1 || !(params[0] instanceof FiltroJugadoresConsulta filtros)) {
            throw new IllegalArgumentException("La consulta de catálogo requiere filtros efectivos.");
        }
        return PlayerCatalogPageCacheKey.from(filtros);
    }
}
