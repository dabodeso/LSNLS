package com.lsnls.config;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Convierte excepciones y textos de error en mensajes comprensibles
 * para alguien que no programa. Nunca debe devolver SQL, clases Java,
 * trazas ni ingles de infraestructura.
 */
public final class MensajesUsuario {

    public static final String GENERICO = "No se ha podido completar la operación. Inténtalo de nuevo.";
    public static final String RED = "No hay conexión con el servidor. Comprueba tu red e inténtalo de nuevo.";
    public static final String SESION = "Tu sesión ha caducado. Vuelve a iniciar sesión.";
    public static final String PERMISOS = "No tienes permisos para realizar esta acción.";
    public static final String SOLO_VER = "Solo tienes permiso para ver, no puedes cambiar nada";
    public static final String CONCURRENCIA = "Otro usuario ha modificado estos datos. Recarga la página e inténtalo de nuevo.";
    public static final String VALIDACION = "Los datos no son válidos. Revisa los campos e inténtalo de nuevo.";
    public static final String NO_ENCONTRADO = "No se ha encontrado lo que buscas.";
    public static final String ARCHIVO_GRANDE = "El archivo es demasiado grande. El tamaño máximo permitido es 10 MB.";
    public static final String RELACIONADOS = "No se puede completar porque hay datos relacionados o duplicados.";
    public static final String OBLIGATORIO = "Falta un dato obligatorio. Revisa los campos e inténtalo de nuevo.";
    public static final String OCUPADA = "La pregunta está ocupada un momento. Espera unos segundos y vuelve a intentarlo.";

    private static final Pattern EMOJIS = Pattern.compile(
            "[\\x{1F300}-\\x{1FAFF}\\x{2600}-\\x{27BF}\\x{FE0F}\\x{200D}]");

    private static final Pattern TECNICO = Pattern.compile(
            "(?i)(failed to fetch|networkerror|load failed|net::err|"
                    + "typeerror|referenceerror|syntaxerror|unexpected token|"
                    + "json\\.parse|is not (a function|defined|iterable)|"
                    + "cannot read propert|sql(state|exception|syntax)|hibernate|jdbc|"
                    + "org\\.springframework|org\\.hibernate|java\\.(lang|sql|io|util)|"
                    + "nested exception|could not (execute|extract|open|obtain|serialize)|"
                    + "no enum constant|optimistic.?lock|objectoptimisticlocking|"
                    + "data integrity|constraint(violation)?|duplicate entry|whitelabel|"
                    + "http/1\\.[01]|content-type:|stack trace|unauthorized:\\s*token|"
                    + "nullpointer|classcastexception|transaction.*rolled back|deadlock|"
                    + "lock wait timeout|unknown column|doesn't exist|data truncated|"
                    + "caused by:|exception in thread|\\bat\\s+[a-z0-9_.$]+\\(|"
                    + "row was updated or deleted|was concurrently updated|"
                    + "\\bundefined\\b|\\[object object\\]|revisa la consola|"
                    + "el body debe ser un json)");

    private MensajesUsuario() {
    }

    public static String sanitizar(String texto) {
        return sanitizar(texto, GENERICO);
    }

    public static String sanitizar(String texto, String fallback) {
        String reserva = (fallback == null || fallback.isBlank()) ? GENERICO : fallback;
        if (texto == null) {
            return reserva;
        }
        String t = quitarEmojis(texto).trim();
        if (t.isEmpty()) {
            return reserva;
        }
        String lower = t.toLowerCase(Locale.ROOT);
        if (esRed(lower)) {
            return RED;
        }
        if (esSesion(lower)) {
            return SESION;
        }
        if (esConcurrencia(lower)) {
            return CONCURRENCIA;
        }
        if (esDatoObligatorio(lower)) {
            return OBLIGATORIO;
        }
        if (esRelacionados(lower)) {
            return RELACIONADOS;
        }
        if (esTecnico(t) || esGenericoIngles(lower)) {
            return reserva;
        }
        return t;
    }

    /**
     * Mensaje para el usuario. Un deadlock o lock wait no se disfraza de éxito
     * ni del texto genérico: se pide reintentar porque la fila está ocupada.
     */
    public static String paraExcepcion(Throwable error) {
        if (esBloqueo(error)) {
            return OCUPADA;
        }
        return sanitizar(error == null ? null : error.getMessage());
    }

    public static boolean esBloqueo(Throwable error) {
        Throwable actual = error;
        int saltos = 0;
        while (actual != null && saltos++ < 12) {
            String mensaje = actual.getMessage();
            if (mensaje != null) {
                String lower = mensaje.toLowerCase(Locale.ROOT);
                if (lower.contains("deadlock")
                        || lower.contains("lock wait timeout")
                        || lower.contains("could not obtain lock")
                        || lower.contains("lock acquisition")) {
                    return true;
                }
            }
            String clase = actual.getClass().getSimpleName().toLowerCase(Locale.ROOT);
            if (clase.contains("cannotacquirelock")
                    || clase.contains("lockacquisition")
                    || clase.contains("pessimisticlock")) {
                return true;
            }
            Throwable siguiente = actual.getCause();
            if (siguiente == actual) {
                break;
            }
            actual = siguiente;
        }
        return false;
    }

    /** SQLState de la causa JDBC (p. ej. 40001 en un lock wait), o cadena vacía. */
    public static String sqlState(Throwable error) {
        Throwable actual = error;
        int saltos = 0;
        while (actual != null && saltos++ < 12) {
            if (actual instanceof java.sql.SQLException) {
                String state = ((java.sql.SQLException) actual).getSQLState();
                return state == null ? "" : state;
            }
            Throwable siguiente = actual.getCause();
            if (siguiente == actual) {
                break;
            }
            actual = siguiente;
        }
        return "";
    }

    public static String causaRaiz(Throwable error) {
        if (error == null) {
            return "";
        }
        Throwable actual = error;
        int saltos = 0;
        while (actual.getCause() != null && actual.getCause() != actual && saltos++ < 12) {
            actual = actual.getCause();
        }
        String mensaje = actual.getMessage();
        return actual.getClass().getSimpleName() + ": " + (mensaje == null ? "" : mensaje);
    }

    public static String de(Throwable error, String accion) {
        String fallback = accion == null || accion.isBlank()
                ? GENERICO
                : "No se ha podido " + accion + ". Inténtalo de nuevo.";
        if (error == null) {
            return fallback;
        }
        return sanitizar(error.getMessage(), fallback);
    }

    public static String permisoDenegado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities() != null) {
            boolean consulta = auth.getAuthorities().stream()
                    .anyMatch(autoridad -> autoridad != null && "ROLE_CONSULTA".equals(autoridad.getAuthority()));
            if (consulta) {
                return SOLO_VER;
            }
        }
        return PERMISOS;
    }

    public static String porHttp(int status) {
        if (status == 401) {
            return SESION;
        }
        if (status == 403) {
            return PERMISOS;
        }
        if (status == 404) {
            return NO_ENCONTRADO;
        }
        if (status == 409) {
            return CONCURRENCIA;
        }
        if (status == 413) {
            return ARCHIVO_GRANDE;
        }
        if (status == 400 || status == 422) {
            return VALIDACION;
        }
        return GENERICO;
    }

    public static boolean esTecnico(String texto) {
        if (texto == null || texto.isBlank()) {
            return true;
        }
        return TECNICO.matcher(texto).find() || texto.contains("\n\tat ");
    }

    static String quitarEmojis(String texto) {
        if (texto == null) {
            return "";
        }
        return EMOJIS.matcher(texto).replaceAll("").replaceAll("\\s{2,}", " ").trim();
    }

    private static boolean esRed(String lower) {
        return lower.contains("failed to fetch")
                || lower.contains("networkerror")
                || lower.contains("load failed")
                || lower.contains("net::err");
    }

    private static boolean esSesion(String lower) {
        return lower.contains("unauthorized")
                || lower.contains("token expirado")
                || lower.contains("token inválido")
                || lower.contains("token invalido")
                || lower.contains("jwt");
    }

    private static boolean esConcurrencia(String lower) {
        return lower.contains("optimistic")
                || lower.contains("concurrencia")
                || lower.contains("row was updated")
                || lower.contains("was concurrently updated");
    }

    private static boolean esDatoObligatorio(String lower) {
        return lower.contains("cannot be null")
                || lower.contains("can't be null")
                || lower.contains("does not have a default value")
                || lower.contains("doesn't have a default value")
                || lower.contains("not-null property");
    }

    private static boolean esRelacionados(String lower) {
        return lower.contains("constraint")
                || lower.contains("duplicate entry")
                || lower.contains("foreign key")
                || lower.contains("integridad");
    }

    private static boolean esGenericoIngles(String lower) {
        return lower.equals("forbidden")
                || lower.equals("access denied")
                || lower.equals("unauthorized")
                || lower.equals("bad request")
                || lower.equals("not found")
                || lower.equals("internal server error")
                || lower.equals("conflict")
                || lower.equals("error")
                || lower.matches("^(error|http error)\\s*\\d{0,3}$");
    }
}
