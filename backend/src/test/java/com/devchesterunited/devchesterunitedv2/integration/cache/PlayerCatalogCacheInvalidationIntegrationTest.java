package com.devchesterunited.devchesterunitedv2.integration.cache;

import com.devchesterunited.devchesterunitedv2.configuration.cache.PlayerCatalogCacheConfiguration;
import com.devchesterunited.devchesterunitedv2.configuration.cache.PlayerCatalogCacheInvalidationAspect;
import com.devchesterunited.devchesterunitedv2.configuration.cache.PlayerCatalogCacheInvalidationListener;
import com.devchesterunited.devchesterunitedv2.service.impl.cache.PlayerCatalogCacheInvalidationPublisher;
import com.devchesterunited.devchesterunitedv2.service.impl.estadisticas.EstadisticasPromocionService;
import com.devchesterunited.devchesterunitedv2.service.impl.estadisticas.SincronizacionCatalogoServiceImpl;
import com.devchesterunited.devchesterunitedv2.service.impl.jugador.JugadorServiceImpl;
import com.devchesterunited.devchesterunitedv2.service.impl.valorizacion.EstrategiaValorizacionBootstrap;
import com.devchesterunited.devchesterunitedv2.service.impl.valorizacion.EstrategiaVisibleServiceImpl;
import com.devchesterunited.devchesterunitedv2.service.impl.valorizacion.ValorizacionJugadorServiceImpl;
import org.aspectj.lang.annotation.After;
import org.aspectj.lang.annotation.AfterReturning;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.AspectJExpressionPointcut;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringJUnitConfig(classes = {
        PlayerCatalogCacheConfiguration.class,
        PlayerCatalogCacheInvalidationListener.class,
        PlayerCatalogCacheInvalidationPublisher.class,
        PlayerCatalogCacheInvalidationAspect.class,
        PlayerCatalogCacheInvalidationIntegrationTest.TransactionConfiguration.class
})
class PlayerCatalogCacheInvalidationIntegrationTest {
    private static final List<String> CACHES = List.of(
            "playerCatalogPages", "playerDetails", "playerRankings");

    @Autowired CacheManager cacheManager;
    @Autowired TransactionTemplate transactionTemplate;
    @Autowired PlayerCatalogCacheInvalidationAspect aspect;

    @BeforeEach
    void prepararCaches() {
        llenarCaches();
    }

    @Test
    void invalidaLasTresCachesSoloDespuesDelCommit() {
        transactionTemplate.executeWithoutResult(status -> {
            aspect.invalidarDespuesDeEscrituraConfirmada();
            assertCachesConValor();
        });

        assertCachesVacias();
    }

    @Test
    void rollbackNoEjecutaFallbackNiInvalidaCaches() {
        assertThatThrownBy(() -> transactionTemplate.executeWithoutResult(status -> {
            aspect.invalidarDespuesDeEscrituraConfirmada();
            throw new IllegalStateException("rollback intencional");
        })).isInstanceOf(IllegalStateException.class);

        assertCachesConValor();
    }

    @Test
    void fallbackInvalidaRevaluacionesConPersistenciasParcialesYaConfirmadas() {
        aspect.invalidarDespuesDeRevaluacion();

        assertCachesVacias();
    }

    @Test
    void aspectoSeEjecutaDentroDelInterceptorTransaccional() {
        Order order = PlayerCatalogCacheInvalidationAspect.class.getAnnotation(Order.class);
        EnableTransactionManagement transacciones = PlayerCatalogCacheConfiguration.class
                .getAnnotation(EnableTransactionManagement.class);

        assertThat(order).isNotNull();
        assertThat(transacciones).isNotNull();
        assertThat(transacciones.order()).isEqualTo(Ordered.LOWEST_PRECEDENCE - 1);
        assertThat(order.value()).isEqualTo(Ordered.LOWEST_PRECEDENCE);
        assertThat(transacciones.order()).isLessThan(order.value());
    }

    @Test
    void pointcutsCubrenSoloLosEscritoresDefinidos() throws NoSuchMethodException {
        AspectJExpressionPointcut escrituras = pointcut("invalidarDespuesDeEscrituraConfirmada",
                AfterReturning.class);
        AspectJExpressionPointcut revaluaciones = pointcut("invalidarDespuesDeRevaluacion", After.class);

        assertThat(escrituras.matches(SincronizacionCatalogoServiceImpl.class.getMethod("sincronizar"),
                SincronizacionCatalogoServiceImpl.class)).isTrue();
        assertThat(escrituras.matches(method(EstadisticasPromocionService.class, "promover"),
                EstadisticasPromocionService.class)).isTrue();
        assertThat(escrituras.matches(EstrategiaVisibleServiceImpl.class.getMethod("seleccionar", String.class, int.class),
                EstrategiaVisibleServiceImpl.class)).isTrue();
        assertThat(escrituras.matches(EstrategiaValorizacionBootstrap.class.getMethod("sincronizar"),
                EstrategiaValorizacionBootstrap.class)).isTrue();
        assertThat(revaluaciones.matches(method(ValorizacionJugadorServiceImpl.class, "ejecutarManual"),
                ValorizacionJugadorServiceImpl.class)).isTrue();
        assertThat(revaluaciones.matches(method(ValorizacionJugadorServiceImpl.class, "ejecutarSemanal"),
                ValorizacionJugadorServiceImpl.class)).isTrue();
        assertThat(escrituras.matches(JugadorServiceImpl.class.getMethod("consultar",
                com.devchesterunited.devchesterunitedv2.service.dto.jugador.FiltroJugadoresConsulta.class),
                JugadorServiceImpl.class)).isFalse();
    }

    private AspectJExpressionPointcut pointcut(String methodName,
            Class<? extends java.lang.annotation.Annotation> annotationType) throws NoSuchMethodException {
        Method advice = PlayerCatalogCacheInvalidationAspect.class.getMethod(methodName);
        String expression = annotationType == After.class
                ? advice.getAnnotation(After.class).value()
                : advice.getAnnotation(AfterReturning.class).value();
        AspectJExpressionPointcut pointcut = new AspectJExpressionPointcut();
        pointcut.setExpression(expression);
        return pointcut;
    }

    private static Method method(Class<?> type, String name) {
        return java.util.Arrays.stream(type.getMethods())
                .filter(candidate -> candidate.getName().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private void llenarCaches() {
        CACHES.forEach(nombre -> cacheManager.getCache(nombre).put("clave", "valor"));
    }

    private void assertCachesConValor() {
        CACHES.forEach(nombre -> assertThat(cacheManager.getCache(nombre).get("clave")).isNotNull());
    }

    private void assertCachesVacias() {
        CACHES.forEach(nombre -> assertThat(cacheManager.getCache(nombre).get("clave")).isNull());
    }

    @Configuration(proxyBeanMethods = false)
    static class TransactionConfiguration {
        @Bean PlatformTransactionManager transactionManager() {
            return new TestTransactionManager();
        }

        @Bean TransactionTemplate transactionTemplate(PlatformTransactionManager transactionManager) {
            return new TransactionTemplate(transactionManager);
        }
    }

    static class TestTransactionManager extends AbstractPlatformTransactionManager {
        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
        }
    }
}
