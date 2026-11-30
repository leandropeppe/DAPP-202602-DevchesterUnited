package com.devchesterunited.devchesterunitedv2.unit.cache;

import com.devchesterunited.devchesterunitedv2.configuration.cache.PlayerCatalogCacheConfiguration;
import com.github.benmanes.caffeine.cache.Cache;
import org.junit.jupiter.api.Test;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.cache.caffeine.CaffeineCacheManager;

import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class PlayerCatalogCacheConfigurationTest {
    private static final List<String> NOMBRES = List.of(
            "playerCatalogPages", "playerDetails", "playerRankings");

    @Test
    void configuraExpiracionLimiteYRechazoDeNulosEnLasTresCaches() {
        CaffeineCacheManager manager = (CaffeineCacheManager) new PlayerCatalogCacheConfiguration()
                .playerCatalogCacheManager();

        assertThat(manager.isAllowNullValues()).isFalse();
        NOMBRES.forEach(nombre -> verificarConfiguracion(manager, nombre));
    }

    @SuppressWarnings("unchecked")
    private static void verificarConfiguracion(CaffeineCacheManager manager, String nombre) {
        CaffeineCache cache = (CaffeineCache) manager.getCache(nombre);
        Cache<Object, Object> nativeCache = (Cache<Object, Object>) cache.getNativeCache();

        assertThat(nativeCache.policy().expireAfterWrite())
                .hasValueSatisfying(policy -> assertThat(policy.getExpiresAfter())
                        .isEqualTo(Duration.ofSeconds(60)));
        assertThat(nativeCache.policy().eviction())
                .hasValueSatisfying(policy -> assertThat(policy.getMaximum()).isEqualTo(500));
        assertThatThrownBy(() -> cache.put("clave", null))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
