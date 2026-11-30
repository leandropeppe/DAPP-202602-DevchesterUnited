package com.devchesterunited.devchesterunitedv2.configuration.cache;

import com.github.benmanes.caffeine.cache.Caffeine;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableCaching
@EnableTransactionManagement(order = Ordered.LOWEST_PRECEDENCE - 1)
public class PlayerCatalogCacheConfiguration {
    private static final Duration EXPIRACION_DESDE_ESCRITURA = Duration.ofSeconds(60);
    private static final long MAXIMO_ENTRADAS = 500;

    @Bean
    public CacheManager playerCatalogCacheManager() {
        CaffeineCacheManager manager = new CaffeineCacheManager();
        manager.setCacheNames(List.of("playerCatalogPages", "playerDetails", "playerRankings"));
        manager.setCaffeine(Caffeine.newBuilder()
                .expireAfterWrite(EXPIRACION_DESDE_ESCRITURA)
                .maximumSize(MAXIMO_ENTRADAS));
        manager.setAllowNullValues(false);
        return manager;
    }
}
