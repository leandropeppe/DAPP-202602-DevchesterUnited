package com.devchesterunited.devchesterunitedv2.configuration.cache;

import com.devchesterunited.devchesterunitedv2.service.impl.cache.PlayerCatalogCacheInvalidationPublisher;
import org.aspectj.lang.annotation.After;
import org.aspectj.lang.annotation.AfterReturning;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class PlayerCatalogCacheInvalidationAspect {
    private final PlayerCatalogCacheInvalidationPublisher publisher;

    public PlayerCatalogCacheInvalidationAspect(PlayerCatalogCacheInvalidationPublisher publisher) {
        this.publisher = publisher;
    }

    @AfterReturning("execution(* com.devchesterunited.devchesterunitedv2.service.impl.estadisticas."
            + "SincronizacionCatalogoServiceImpl.sincronizar(..))"
            + " || execution(* com.devchesterunited.devchesterunitedv2.service.impl.estadisticas."
            + "EstadisticasPromocionService.promover(..))"
            + " || execution(* com.devchesterunited.devchesterunitedv2.service.impl.valorizacion."
            + "EstrategiaVisibleServiceImpl.seleccionar(..))"
            + " || execution(* com.devchesterunited.devchesterunitedv2.service.impl.valorizacion."
            + "EstrategiaValorizacionBootstrap.sincronizar(..))")
    public void invalidarDespuesDeEscrituraConfirmada() {
        publisher.publicarTrasModificacion();
    }

    @After("execution(* com.devchesterunited.devchesterunitedv2.service.impl.valorizacion."
            + "ValorizacionJugadorServiceImpl.ejecutarManual(..))"
            + " || execution(* com.devchesterunited.devchesterunitedv2.service.impl.valorizacion."
            + "ValorizacionJugadorServiceImpl.ejecutarSemanal(..))")
    public void invalidarDespuesDeRevaluacion() {
        publisher.publicarTrasModificacion();
    }
}
