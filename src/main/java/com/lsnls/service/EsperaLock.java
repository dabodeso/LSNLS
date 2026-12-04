package com.lsnls.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.persistence.EntityManager;
import javax.persistence.FlushModeType;

/**
 * Acota la espera de un lock de InnoDB a unos segundos y evita que Hibernate
 * meta otro UPDATE de una entidad sucia delante (o detrás) del SQL nativo.
 * El modo COMMIT no vuelca el persistence context antes de una query nativa;
 * al cerrar se restaura el modo y el timeout de la sesión.
 */
final class EsperaLock {

    static final int SEGUNDOS = 2;
    private static final int DEFECTO_MYSQL = 50;

    private static final Logger log = LoggerFactory.getLogger(EsperaLock.class);

    private EsperaLock() {
    }

    static Ventana abrir(EntityManager entityManager) {
        FlushModeType modoAnterior = null;
        try {
            modoAnterior = entityManager.getFlushMode();
        } catch (RuntimeException e) {
            log.warn("[LOCK] No se pudo leer el flush mode: {}", e.getMessage());
        }
        try {
            entityManager.setFlushMode(FlushModeType.COMMIT);
        } catch (RuntimeException e) {
            log.warn("[LOCK] No se pudo fijar el flush mode: {}", e.getMessage());
        }
        try {
            Integer anterior = leer(entityManager);
            fijar(entityManager, SEGUNDOS);
            return new Ventana(entityManager, modoAnterior, anterior == null ? DEFECTO_MYSQL : anterior);
        } catch (RuntimeException e) {
            restaurarModo(entityManager, modoAnterior);
            throw e;
        }
    }

    private static Integer leer(EntityManager entityManager) {
        try {
            Object value = entityManager.createNativeQuery("SELECT @@SESSION.innodb_lock_wait_timeout")
                .getSingleResult();
            Integer segundos = comoSegundos(value);
            return segundos != null && segundos > 0 ? segundos : null;
        } catch (RuntimeException e) {
            log.warn("[LOCK] No se pudo leer innodb_lock_wait_timeout: {}", e.getMessage());
            return null;
        }
    }

    private static Integer comoSegundos(Object value) {
        if (value instanceof Number) {
            return ((Number) value).intValue();
        }
        if (value instanceof Object[] && ((Object[]) value).length > 0) {
            return comoSegundos(((Object[]) value)[0]);
        }
        if (value == null) {
            return null;
        }
        try {
            return Integer.parseInt(value.toString().trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void fijar(EntityManager entityManager, int segundos) {
        entityManager.createNativeQuery("SET SESSION innodb_lock_wait_timeout = " + segundos).executeUpdate();
    }

    private static void restaurarModo(EntityManager entityManager, FlushModeType modo) {
        if (modo == null) {
            return;
        }
        try {
            entityManager.setFlushMode(modo);
        } catch (RuntimeException e) {
            log.warn("[LOCK] No se pudo restaurar el flush mode: {}", e.getMessage());
        }
    }

    static final class Ventana implements AutoCloseable {
        private final EntityManager entityManager;
        private final FlushModeType modoAnterior;
        private final int timeoutAnterior;
        private boolean cerrada;

        private Ventana(EntityManager entityManager, FlushModeType modoAnterior, int timeoutAnterior) {
            this.entityManager = entityManager;
            this.modoAnterior = modoAnterior;
            this.timeoutAnterior = timeoutAnterior;
        }

        @Override
        public void close() {
            if (cerrada) {
                return;
            }
            cerrada = true;
            try {
                fijar(entityManager, timeoutAnterior);
            } catch (RuntimeException e) {
                log.warn("[LOCK] No se pudo restaurar innodb_lock_wait_timeout: {}", e.getMessage());
            }
            restaurarModo(entityManager, modoAnterior);
        }
    }
}
