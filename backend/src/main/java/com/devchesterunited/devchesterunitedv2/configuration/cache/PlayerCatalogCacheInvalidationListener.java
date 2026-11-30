package com.devchesterunited.devchesterunitedv2.configuration.cache;

import com.devchesterunited.devchesterunitedv2.service.event.PlayerCatalogChangedEvent;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.util.List;

@Component
public class PlayerCatalogCacheInvalidationListener {
    private static final List<String> CACHES = List.of(
            "playerCatalogPages", "playerDetails", "playerRankings");

    private final CacheManager cacheManager;

    public PlayerCatalogCacheInvalidationListener(CacheManager cacheManager) {
        this.cacheManager = cacheManager;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void invalidarTrasConfirmacion(PlayerCatalogChangedEvent evento) {
        CACHES.stream()
                .map(cacheManager::getCache)
                .filter(java.util.Objects::nonNull)
                .forEach(org.springframework.cache.Cache::clear);
    }
}
