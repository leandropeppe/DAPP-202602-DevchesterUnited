package com.devchesterunited.devchesterunitedv2.service.impl.cache;

import com.devchesterunited.devchesterunitedv2.service.event.PlayerCatalogChangedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Component;

@Component
public class PlayerCatalogCacheInvalidationPublisher {
    private final ApplicationEventPublisher eventos;

    public PlayerCatalogCacheInvalidationPublisher(ApplicationEventPublisher eventos) {
        this.eventos = eventos;
    }

    public void publicarTrasModificacion() {
        eventos.publishEvent(PlayerCatalogChangedEvent.INSTANCE);
    }
}
