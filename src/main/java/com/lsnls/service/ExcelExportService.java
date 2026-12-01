package com.lsnls.service;

import com.lsnls.config.SlotsJornada;
import com.lsnls.entity.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.RegionUtil;
import org.apache.poi.xssf.usermodel.DefaultIndexedColorMap;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Genera el Excel de una jornada.
 *
 * Antes de completar: layout exacto de {@code PLANTILLA JORNADAS PARA BBDD.XLSX}
 * (hojas CUESTIONARIOS / COMBOS, título de jornada, bloques por slot 1–6 con
 * {@code CUESTIONARIO N (ID: x)} / {@code COMBO N (ID: x)}, pie vacío para grabación).
 *
 * Completada / post-grabación (con datos de pie): una pestaña por concursante,
 * pie relleno, nº de combo del concursante en A6 y la pregunta usada de ese
 * combo en la 5.ª fila (bajo el nivel 4) si existe.
 */
@Service
public class ExcelExportService {

    /** Clave de opciones con los combos de origen por combo derivado: id -> "312/216". */
    public static final String OPCION_ANCESTROS_COMBO = "ancestrosCombo";

    /** Pie de cada cuestionario: id -> DatosPieBloque. */
    public static final String OPCION_PIE_CUESTIONARIO = "pieCuestionario";

    /** Pie de cada combo: id -> DatosPieBloque. (plantilla / compat; no crea pestañas en completada) */
    public static final String OPCION_PIE_COMBO = "pieCombo";

    /** Valores de las filas de cierre de un bloque. */
    public static class DatosPieBloque {
        public final String concursante;
        public final String resultado;
        public final String grabacion;
        /** Contenido de NOTAS GUION: notas de grabación del concursante. */
        public final String notasGuion;
        /** Contenido de NOTAS DIRECCIÓN (cuestionario/combo). */
        public final String notasDireccion;
        /** Valoración del guionista (p. ej. 2, 1+); va en rojo en A3–A5 fusionadas. */
        public final String valoracionGuionista;
        /** Nombre corto para la pestaña Excel (nombre del concursante). */
        public final String nombreHoja;
        /** Pregunta del combo usada en grabación; va en la 5.ª fila bajo el nivel 4. */
        public final Pregunta preguntaMultiplicadora;
        /** Id del combo del concursante; va en A6 solo en Excel post-grabación. */
        public final Long idCombo;

        public DatosPieBloque(String concursante, String resultado, String grabacion, String notasGuion) {
            this(concursante, resultado, grabacion, notasGuion, null, null, null, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String nombreHoja) {
            this(concursante, resultado, grabacion, notasGuion, null, null, nombreHoja, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String nombreHoja, Pregunta preguntaMultiplicadora) {
            this(concursante, resultado, grabacion, notasGuion, null, null, nombreHoja,
                    preguntaMultiplicadora, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora) {
            this(concursante, resultado, grabacion, notasGuion, null, valoracionGuionista,
                    nombreHoja, preguntaMultiplicadora, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String notasDireccion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora) {
            this(concursante, resultado, grabacion, notasGuion, notasDireccion, valoracionGuionista,
                    nombreHoja, preguntaMultiplicadora, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String notasDireccion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora, Long idCombo) {
            this.concursante = concursante;
            this.resultado = resultado;
            this.grabacion = grabacion;
            this.notasGuion = notasGuion;
            this.notasDireccion = notasDireccion;
            this.valoracionGuionista = valoracionGuionista;
            this.nombreHoja = nombreHoja;
            this.preguntaMultiplicadora = preguntaMultiplicadora;
            this.idCombo = idCombo;
        }
    }

    // ---- Layout post-grabación (una pestaña por concursante) ----
    private static final String[] CABECERA_CUESTIONARIOS_POST =
            {"CUEST", "NIVEL", "PREGUNTA", "RESPUESTA", "DATOS EXTRA", "REC"};
    private static final double[] ANCHOS_CUESTIONARIOS_POST = {6.9, 6.7, 50.6, 19.6, 44.3, 8.4};
    private static final int ULTIMA_COL_CUEST_POST = CABECERA_CUESTIONARIOS_POST.length - 1;
    private static final int ULTIMA_COL_ETIQUETA_PIE_CUEST_POST = 1;

    private static final int FILAS_PREGUNTA_CUESTIONARIO_POST = 5;
    private static final int PREGUNTAS_CUESTIONARIO = 4;
    private static final int PREGUNTAS_COMBO = 3;

    private static final float ALTO_CABECERA = 15f;
    private static final float ALTO_PREGUNTA_CUESTIONARIO = 39.9f;
    private static final float ALTO_PIE_CUESTIONARIO = 33f;
    private static final float ALTO_NOTAS_DIRECCION_CUESTIONARIO = 80f;
    private static final float ALTO_NOTAS_CUESTIONARIO = 216f;

    // ---- Layout plantilla BBDD (pre-completada) ----
    // Anchos/alturas tomados de PLANTILLA JORNADAS PARA BBDD.XLSX (attrs width/ht).
    private static final String[] CABECERA_CUESTIONARIOS_PLANTILLA =
            {"TEMÁTICA", "NIVEL", "PREGUNTA", "RESPUESTA", "DATOS EXTRA", "REC"};
    private static final double[] ANCHOS_CUESTIONARIOS_PLANTILLA =
            {13.7109375, 7.7109375, 44.7109375, 20.5703125, 37.7109375, 7.7109375};

    private static final String[] CABECERA_COMBOS_PLANTILLA =
            {"TEMÁTICA", "TIPO", "FAC", "NIVEL", "PREGUNTA", "RESPUESTA", "DATOS EXTRA", "REC"};
    private static final double[] ANCHOS_COMBOS_PLANTILLA =
            {12.7109375, 6.7109375, 6.7109375, 6.7109375, 44.7109375, 16.7109375, 30.7109375, 6.7109375};

    private static final String[] PIE_PLANTILLA =
            {"CONCURSANTE:", "RESULTADO:", "GRABACION:", "NOTAS DIRECCIÓN:", "NOTAS GUION:"};
    /** Alturas del pie CUESTIONARIOS (CONCURSANTE…NOTAS GUION); predominante en plantilla. */
    private static final float[] ALTOS_PIE_CUESTIONARIO_PLANTILLA = {33f, 33f, 33f, 33f, 195f};
    /** Alturas del pie COMBOS; predominante en plantilla. */
    private static final float[] ALTOS_PIE_COMBO_PLANTILLA = {33f, 33f, 33f, 33f, 210f};

    private static final float ALTO_TITULO_PLANTILLA = 21f;
    private static final float ALTO_BLOQUE_PLANTILLA = 15.75f;
    private static final float ALTO_CABECERA_PLANTILLA = 15f;
    private static final float ALTO_PREGUNTA_CUESTIONARIO_PLANTILLA = 39.95f;
    private static final float ALTO_PREGUNTA_COMBO_PLANTILLA = 50.1f;

    /** Azul grisáceo claro (título): RGB(176, 190, 208) / #B0BED0. */
    private static final byte[] COLOR_TITULO_PLANTILLA = {(byte) 176, (byte) 190, (byte) 208};
    /** Gris del encabezado de bloque. */
    private static final byte[] COLOR_BLOQUE_PLANTILLA = {(byte) 192, (byte) 192, (byte) 192};
    /** Azul grisáceo claro de cabeceras / etiquetas de pie (mismo tono que el título). */
    private static final byte[] COLOR_CABECERA_PLANTILLA = {(byte) 176, (byte) 190, (byte) 208};

    /**
     * Exporta una jornada a Excel con la configuración por defecto.
     */
    public byte[] exportarJornada(Jornada jornada) throws IOException {
        return exportarJornada(jornada, null);
    }

    /**
     * Exporta una jornada a Excel.
     *
     * @param jornada  La jornada a exportar
     * @param opciones Opciones de configuración:
     *                 {@link #OPCION_ANCESTROS_COMBO}, mapa id combo → orígenes;
     *                 {@link #OPCION_PIE_CUESTIONARIO} / {@link #OPCION_PIE_COMBO},
     *                 mapas id → {@link DatosPieBloque}.
     * @return Bytes del archivo Excel generado
     */
    public byte[] exportarJornada(Jornada jornada, Map<String, Object> opciones) throws IOException {
        Map<Long, String> ancestros = leerAncestros(opciones);
        Map<Long, DatosPieBloque> pieCuestionarios = leerPies(opciones, OPCION_PIE_CUESTIONARIO);
        boolean porConcursante = !pieCuestionarios.isEmpty();

        try (XSSFWorkbook workbook = new XSSFWorkbook()) {
            Estilos estilos = new Estilos(workbook);

            if (porConcursante) {
                crearHojasPorConcursante(workbook, jornada, estilos, pieCuestionarios);
            } else {
                Sheet hojaCuestionarios = workbook.createSheet("CUESTIONARIOS");
                crearHojaCuestionariosPlantilla(hojaCuestionarios, jornada, estilos);

                Sheet hojaCombos = workbook.createSheet("COMBOS");
                crearHojaCombosPlantilla(hojaCombos, jornada, estilos, ancestros);
            }

            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
    }

    /**
     * Una pestaña por concursante (cuestionario), nombrada con su nombre.
     * Solo incluye cuestionarios con concursante asignado (entrada en pie).
     * El nº de combo y la pregunta usada del concursante (si hay pie) van en A6 / 5.ª fila.
     */
    private void crearHojasPorConcursante(Workbook workbook, Jornada jornada, Estilos estilos,
                                          Map<Long, DatosPieBloque> pieCuestionarios) {
        Set<String> nombresUsados = new LinkedHashSet<>();
        String nombreJornada = jornada.getNombre();
        List<Cuestionario> cuestionarios = jornada.getCuestionariosPorSlot();

        for (Cuestionario cuestionario : cuestionarios) {
            if (cuestionario == null || cuestionario.getId() == null) {
                continue;
            }
            DatosPieBloque pie = pieCuestionarios.get(cuestionario.getId());
            if (pie == null) {
                continue;
            }
            Pregunta multiplicadora = pie.preguntaMultiplicadora;
            String titulo = nombrePestana(
                    pie.nombreHoja != null ? pie.nombreHoja : null,
                    "Cuest " + cuestionario.getId(),
                    nombresUsados);
            Sheet hoja = workbook.createSheet(titulo);
            for (int i = 0; i < ANCHOS_CUESTIONARIOS_POST.length; i++) {
                hoja.setColumnWidth(i, excelWidth(ANCHOS_CUESTIONARIOS_POST[i]));
            }
            configurarPagina(hoja, titulo + " - " + nombreJornada, nombreJornada);
            crearBloqueCuestionarioPost(hoja, cuestionario, 0, estilos, pie, multiplicadora);
        }
    }

    /** Resuelve la pregunta marcada como usada en un combo, o null si no hay. */
    static Pregunta preguntaUsadaDelCombo(Combo combo) {
        if (combo == null || combo.getPreguntaUsadaId() == null || combo.getPreguntas() == null) {
            return null;
        }
        Long usadaId = combo.getPreguntaUsadaId();
        for (PreguntaCombo pc : combo.getPreguntas()) {
            if (pc.getPregunta() != null && usadaId.equals(pc.getPregunta().getId())) {
                return pc.getPregunta();
            }
        }
        return null;
    }

    /** Excel limita el nombre de hoja a 31 caracteres y prohíbe \ / ? * [ ] : */
    static String nombrePestana(String preferido, String respaldo, Set<String> usados) {
        String base = sanitizarNombreHoja(preferido);
        if (base.isEmpty()) {
            base = sanitizarNombreHoja(respaldo);
        }
        if (base.isEmpty()) {
            base = "Sin nombre";
        }
        String candidato = base;
        int n = 2;
        while (contieneIgnorandoMayusculas(usados, candidato)) {
            String sufijo = " (" + n + ")";
            int maxBase = Math.max(1, 31 - sufijo.length());
            candidato = base.substring(0, Math.min(base.length(), maxBase)) + sufijo;
            n++;
        }
        usados.add(candidato);
        return candidato;
    }

    private static boolean contieneIgnorandoMayusculas(Set<String> usados, String candidato) {
        for (String u : usados) {
            if (u.equalsIgnoreCase(candidato)) {
                return true;
            }
        }
        return false;
    }

    private static String sanitizarNombreHoja(String bruto) {
        if (bruto == null) {
            return "";
        }
        String limpio = bruto.trim().replaceAll("[\\\\/?*\\[\\]:]", " ").replaceAll("\\s+", " ").trim();
        if (limpio.length() > 31) {
            limpio = limpio.substring(0, 31).trim();
        }
        return limpio;
    }

    @SuppressWarnings("unchecked")
    private Map<Long, String> leerAncestros(Map<String, Object> opciones) {
        if (opciones == null) {
            return Collections.emptyMap();
        }
        Object valor = opciones.get(OPCION_ANCESTROS_COMBO);
        return valor instanceof Map ? (Map<Long, String>) valor : Collections.emptyMap();
    }

    @SuppressWarnings("unchecked")
    private Map<Long, DatosPieBloque> leerPies(Map<String, Object> opciones, String clave) {
        if (opciones == null) {
            return Collections.emptyMap();
        }
        Object valor = opciones.get(clave);
        return valor instanceof Map ? (Map<Long, DatosPieBloque>) valor : Collections.emptyMap();
    }

    /**
     * Texto de la fila CONCURSANTE:
     * {@code numero nombre, edad, (lugar) - profesion |Redes sociales| [NOLOSABELOTODO]}.
     * NOLOSABELOTODO solo si aparece en momentos destacados (sin mirar mayúsculas).
     */
    public static String textoConcursantePie(Concursante c) {
        if (c == null) {
            return "";
        }
        String numero = c.getNumeroConcursante() != null ? String.valueOf(c.getNumeroConcursante()) : "";
        String nombre = textoOVacio(c.getNombre());
        String edad = textoOVacio(c.getEdad());
        String lugar = textoOVacio(c.getLugar());
        String profesion = textoOVacio(c.getOcupacion());
        String redes = textoOVacio(c.getRedesSociales());
        StringBuilder sb = new StringBuilder();
        if (!numero.isEmpty()) {
            sb.append(numero);
            if (!nombre.isEmpty()) {
                sb.append(' ');
            }
        }
        sb.append(nombre).append(", ").append(edad)
                .append(", (").append(lugar).append(") - ").append(profesion)
                .append(" |").append(redes).append("|");
        String momentos = c.getMomentosDestacados();
        if (momentos != null && momentos.toLowerCase(Locale.ROOT).contains("nolosabelotodo")) {
            sb.append(" NOLOSABELOTODO");
        }
        return sb.toString();
    }

    private static String textoOVacio(String valor) {
        return valor != null ? valor.trim() : "";
    }

    // ---------------------------------------------------------- PLANTILLA BBDD

    private void crearHojaCuestionariosPlantilla(Sheet sheet, Jornada jornada, Estilos estilos) {
        for (int i = 0; i < ANCHOS_CUESTIONARIOS_PLANTILLA.length; i++) {
            sheet.setColumnWidth(i, excelWidth(ANCHOS_CUESTIONARIOS_PLANTILLA[i]));
        }

        int ultimaCol = CABECERA_CUESTIONARIOS_PLANTILLA.length - 1;
        int fila = 0;
        fila = crearTituloPlantilla(sheet, fila, "JORNADA: " + tituloJornada(jornada),
                ultimaCol, estilos.tituloPlantilla);
        fila++; // fila en blanco

        List<Cuestionario> slots = jornada.getCuestionariosPorSlot();
        for (int i = 0; i < SlotsJornada.TOTAL; i++) {
            Cuestionario cuestionario = i < slots.size() ? slots.get(i) : null;
            fila = crearBloqueCuestionarioPlantilla(sheet, cuestionario, i + 1, fila, estilos, ultimaCol);
            if (i < SlotsJornada.TOTAL - 1) {
                fila += 2; // dos filas en blanco entre bloques
            }
        }
    }

    private void crearHojaCombosPlantilla(Sheet sheet, Jornada jornada, Estilos estilos,
                                         Map<Long, String> ancestros) {
        for (int i = 0; i < ANCHOS_COMBOS_PLANTILLA.length; i++) {
            sheet.setColumnWidth(i, excelWidth(ANCHOS_COMBOS_PLANTILLA[i]));
        }

        int ultimaCol = CABECERA_COMBOS_PLANTILLA.length - 1;
        int fila = 0;
        fila = crearTituloPlantilla(sheet, fila, "COMBOS - JORNADA: " + tituloJornada(jornada),
                ultimaCol, estilos.tituloPlantilla);
        fila++; // fila en blanco

        List<Combo> slots = jornada.getCombosPorSlot();
        for (int i = 0; i < SlotsJornada.TOTAL; i++) {
            Combo combo = i < slots.size() ? slots.get(i) : null;
            fila = crearBloqueComboPlantilla(sheet, combo, i + 1, fila, estilos, ancestros, ultimaCol);
            if (i < SlotsJornada.TOTAL - 1) {
                fila += 2;
            }
        }
    }

    private String tituloJornada(Jornada jornada) {
        String nombre = textoOVacio(jornada.getNombre());
        if (nombre.isEmpty()) {
            nombre = "Jornada";
        }
        String fecha = jornada.getFechaJornada() != null ? jornada.getFechaJornada().toString() : "";
        return fecha.isEmpty() ? nombre : nombre + " - " + fecha;
    }

    private int crearTituloPlantilla(Sheet sheet, int fila, String texto, int ultimaCol, CellStyle estilo) {
        Row row = sheet.createRow(fila);
        row.setHeightInPoints(ALTO_TITULO_PLANTILLA);
        escribir(row, 0, texto, estilo);
        for (int c = 1; c <= ultimaCol; c++) {
            escribir(row, c, "", estilo);
        }
        combinarConBorde(sheet, fila, 0, ultimaCol);
        return fila + 1;
    }

    private int crearBloqueCuestionarioPlantilla(Sheet sheet, Cuestionario cuestionario, int numeroSlot,
                                                 int filaInicial, Estilos estilos, int ultimaCol) {
        int fila = filaInicial;
        String idTexto = cuestionario != null && cuestionario.getId() != null
                ? String.valueOf(cuestionario.getId()) : "";
        fila = escribirTituloBloquePlantilla(sheet, fila,
                "CUESTIONARIO " + numeroSlot + " (ID: " + idTexto + ")", ultimaCol, estilos.bloquePlantilla);

        fila = crearCabeceraPlantilla(sheet, fila, CABECERA_CUESTIONARIOS_PLANTILLA, estilos.cabeceraPlantilla);

        String tematica = cuestionario != null ? textoOVacio(cuestionario.getTematica()) : "";
        List<PreguntaCuestionario> preguntas = cuestionario != null
                ? preguntasOrdenadasPorNivel(cuestionario) : Collections.emptyList();

        for (int i = 0; i < PREGUNTAS_CUESTIONARIO; i++) {
            Row row = sheet.createRow(fila++);
            row.setHeightInPoints(ALTO_PREGUNTA_CUESTIONARIO_PLANTILLA);
            PreguntaCuestionario pc = i < preguntas.size() ? preguntas.get(i) : null;
            Pregunta pregunta = pc != null ? pc.getPregunta() : null;
            escribir(row, 0, tematica, estilos.datoPlantilla);
            escribir(row, 1, nivelPlantilla(pregunta), estilos.datoPlantilla);
            escribir(row, 2, pregunta != null ? textoOVacio(pregunta.getPregunta()) : "", estilos.datoPlantilla);
            escribir(row, 3, pregunta != null ? textoOVacio(pregunta.getRespuesta()) : "", estilos.datoPlantilla);
            escribir(row, 4, pregunta != null ? textoOVacio(pregunta.getDatosExtra()) : "", estilos.datoPlantilla);
            escribir(row, 5, "", estilos.datoPlantilla);
        }

        return crearPiePlantilla(sheet, fila, ultimaCol, ALTOS_PIE_CUESTIONARIO_PLANTILLA, estilos);
    }

    private int crearBloqueComboPlantilla(Sheet sheet, Combo combo, int numeroSlot, int filaInicial,
                                          Estilos estilos, Map<Long, String> ancestros, int ultimaCol) {
        int fila = filaInicial;
        String idTexto = etiquetaIdComboPlantilla(combo, ancestros);
        fila = escribirTituloBloquePlantilla(sheet, fila,
                "COMBO " + numeroSlot + " (ID: " + idTexto + ")", ultimaCol, estilos.bloquePlantilla);

        fila = crearCabeceraPlantilla(sheet, fila, CABECERA_COMBOS_PLANTILLA, estilos.cabeceraPlantilla);

        String tematica = combo != null ? textoOVacio(combo.getTematica()) : "";
        String tipo = combo != null && combo.getTipo() != null ? combo.getTipo().name() : "";
        List<PreguntaCombo> preguntas = combo != null
                ? preguntasOrdenadasPorFactor(combo) : Collections.emptyList();

        for (int i = 0; i < PREGUNTAS_COMBO; i++) {
            Row row = sheet.createRow(fila++);
            row.setHeightInPoints(ALTO_PREGUNTA_COMBO_PLANTILLA);
            PreguntaCombo pc = i < preguntas.size() ? preguntas.get(i) : null;
            Pregunta pregunta = pc != null ? pc.getPregunta() : null;
            escribir(row, 0, tematica, estilos.datoPlantilla);
            escribir(row, 1, tipo, estilos.datoPlantilla);
            escribir(row, 2, pc != null ? factorCorto(pc) : "", estilos.datoPlantilla);
            escribir(row, 3, nivelPlantilla(pregunta), estilos.datoPlantilla);
            escribir(row, 4, pregunta != null ? textoOVacio(pregunta.getPregunta()) : "", estilos.datoPlantilla);
            escribir(row, 5, pregunta != null ? textoOVacio(pregunta.getRespuesta()) : "", estilos.datoPlantilla);
            escribir(row, 6, pregunta != null ? textoOVacio(pregunta.getDatosExtra()) : "", estilos.datoPlantilla);
            escribir(row, 7, "", estilos.datoPlantilla);
        }

        return crearPiePlantilla(sheet, fila, ultimaCol, ALTOS_PIE_COMBO_PLANTILLA, estilos);
    }

    /** Id del combo en el título del bloque; si es reciclado, incluye orígenes como en producción. */
    private String etiquetaIdComboPlantilla(Combo combo, Map<Long, String> ancestros) {
        if (combo == null || combo.getId() == null) {
            return "";
        }
        String cadena = ancestros.get(combo.getId());
        if (cadena == null || cadena.isEmpty()) {
            return String.valueOf(combo.getId());
        }
        return combo.getId() + " (" + cadena + ")";
    }

    private int escribirTituloBloquePlantilla(Sheet sheet, int fila, String texto, int ultimaCol,
                                              CellStyle estilo) {
        Row row = sheet.createRow(fila);
        row.setHeightInPoints(ALTO_BLOQUE_PLANTILLA);
        escribir(row, 0, texto, estilo);
        for (int c = 1; c <= ultimaCol; c++) {
            escribir(row, c, "", estilo);
        }
        combinarConBorde(sheet, fila, 0, ultimaCol);
        return fila + 1;
    }

    private int crearCabeceraPlantilla(Sheet sheet, int fila, String[] titulos, CellStyle estilo) {
        Row row = sheet.createRow(fila);
        row.setHeightInPoints(ALTO_CABECERA_PLANTILLA);
        for (int i = 0; i < titulos.length; i++) {
            escribir(row, i, titulos[i], estilo);
        }
        return fila + 1;
    }

    private int crearPiePlantilla(Sheet sheet, int filaInicial, int ultimaCol, float[] altosPie,
                                  Estilos estilos) {
        int fila = filaInicial;
        for (int i = 0; i < PIE_PLANTILLA.length; i++) {
            Row row = sheet.createRow(fila);
            row.setHeightInPoints(altosPie[i]);
            escribir(row, 0, PIE_PLANTILLA[i], estilos.etiquetaPiePlantilla);
            for (int c = 1; c <= ultimaCol; c++) {
                escribir(row, c, "", estilos.datoPlantilla);
            }
            fila++;
        }
        return fila;
    }

    /** Plantilla BBDD: 1LS, 2NLS, 3LS, 4NLS (sin convertir NLS→NOLS). */
    private String nivelPlantilla(Pregunta pregunta) {
        if (pregunta == null || pregunta.getNivel() == null) {
            return "";
        }
        return pregunta.getNivel().name().replace("_", "");
    }

    // ---------------------------------------------------- POST-GRABACIÓN

    private int crearBloqueCuestionarioPost(Sheet sheet, Cuestionario cuestionario, int filaInicial,
                                            Estilos estilos, DatosPieBloque pie, Pregunta multiplicadora) {
        int filaActual = crearCabecera(sheet, filaInicial, CABECERA_CUESTIONARIOS_POST, estilos);
        int filaInicioValoracion = filaActual + 1;

        List<PreguntaCuestionario> preguntas = preguntasOrdenadasPorNivel(cuestionario);
        String idCuestionario = cuestionario.getId() != null ? String.valueOf(cuestionario.getId()) : "";
        String idComboTexto = pie != null && pie.idCombo != null ? String.valueOf(pie.idCombo) : "";
        String valoracion = pie != null ? textoOVacio(pie.valoracionGuionista) : "";

        for (int i = 0; i < FILAS_PREGUNTA_CUESTIONARIO_POST; i++) {
            Row fila = sheet.createRow(filaActual++);
            fila.setHeightInPoints(ALTO_PREGUNTA_CUESTIONARIO);
            PreguntaCuestionario pc = i < Math.min(PREGUNTAS_CUESTIONARIO, preguntas.size()) ? preguntas.get(i) : null;
            Pregunta pregunta = pc != null ? pc.getPregunta()
                    : (i == PREGUNTAS_CUESTIONARIO ? multiplicadora : null);

            if (i == 0) {
                escribir(fila, 0, idCuestionario, estilos.primeraColumnaCentrada);
            } else if (i == 1) {
                escribir(fila, 0, valoracion, estilos.valoracionGuionista);
            } else if (i < PREGUNTAS_CUESTIONARIO) {
                escribir(fila, 0, "", estilos.valoracionGuionista);
            } else {
                escribir(fila, 0, idComboTexto, estilos.primeraColumnaCentrada);
            }
            escribir(fila, 1, nivelCortoPost(pregunta), estilos.datoPlano);
            escribir(fila, 2, pregunta != null ? pregunta.getPregunta() : "", estilos.datoAjustado);
            escribir(fila, 3, pregunta != null ? pregunta.getRespuesta() : "", estilos.datoAjustado);
            escribir(fila, 4, pregunta != null && pregunta.getDatosExtra() != null ? pregunta.getDatosExtra() : "",
                    estilos.datoAjustado);
            escribir(fila, 5, "", estilos.datoPlano);
        }
        combinarVerticalConBorde(sheet, filaInicioValoracion, filaInicioValoracion + 2, 0);

        filaActual = crearFilaPie(sheet, filaActual, "CONCURSANTE",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_PIE_CUESTIONARIO, estilos,
                pie != null ? pie.concursante : null, true);
        filaActual = crearFilaPie(sheet, filaActual, "RESULTADO",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_PIE_CUESTIONARIO, estilos,
                pie != null ? pie.resultado : null, true);
        filaActual = crearFilaPie(sheet, filaActual, "GRABACIÓN",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_PIE_CUESTIONARIO, estilos,
                pie != null ? pie.grabacion : null, true);
        filaActual = crearFilaPie(sheet, filaActual, "NOTAS DIRECCIÓN",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_NOTAS_DIRECCION_CUESTIONARIO, estilos,
                pie != null ? pie.notasDireccion : null, false);
        filaActual = crearFilaPie(sheet, filaActual, "NOTAS GUION",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_NOTAS_CUESTIONARIO, estilos,
                pie != null ? pie.notasGuion : null, false);

        sheet.setRowBreak(filaActual - 1);
        return filaActual;
    }

    private List<PreguntaCuestionario> preguntasOrdenadasPorNivel(Cuestionario cuestionario) {
        if (cuestionario.getPreguntas() == null) {
            return Collections.emptyList();
        }
        List<PreguntaCuestionario> preguntas = new ArrayList<>(cuestionario.getPreguntas());
        preguntas.sort(Comparator.comparingInt(pc -> ordenNivel(pc.getPregunta())));
        return preguntas;
    }

    private int ordenNivel(Pregunta pregunta) {
        if (pregunta == null || pregunta.getNivel() == null) {
            return Integer.MAX_VALUE;
        }
        String digitos = pregunta.getNivel().name().replaceAll("\\D+", "");
        return digitos.isEmpty() ? Integer.MAX_VALUE : Integer.parseInt(digitos);
    }

    private List<PreguntaCombo> preguntasOrdenadasPorFactor(Combo combo) {
        if (combo.getPreguntas() == null) {
            return Collections.emptyList();
        }
        List<PreguntaCombo> preguntas = new ArrayList<>(combo.getPreguntas());
        preguntas.sort(Comparator.comparingInt(pc -> pc.getPosicion() != null ? pc.getPosicion() : 999));
        return preguntas;
    }

    private String factorCorto(PreguntaCombo pc) {
        String factor = pc.getFactorMultiplicacion();
        if (factor == null || factor.trim().isEmpty()) {
            return "";
        }
        String digitos = factor.replaceAll("\\D+", "");
        return digitos.isEmpty() ? factor.trim().toUpperCase() : "X" + digitos;
    }

    // ------------------------------------------------------------------- COMPARTIDO

    private int crearCabecera(Sheet sheet, int fila, String[] titulos, Estilos estilos) {
        Row filaCabecera = sheet.createRow(fila);
        filaCabecera.setHeightInPoints(ALTO_CABECERA);
        for (int i = 0; i < titulos.length; i++) {
            escribir(filaCabecera, i, titulos[i], estilos.cabecera);
        }
        return fila + 1;
    }

    private int crearFilaPie(Sheet sheet, int fila, String etiqueta, int ultimaColumnaEtiqueta,
                             int ultimaColumnaValor, float alto, Estilos estilos, String valor,
                             boolean centrarValor) {
        Row filaPie = sheet.createRow(fila);
        filaPie.setHeightInPoints(alto);

        escribir(filaPie, 0, etiqueta, estilos.primeraColumna);
        for (int i = 1; i <= ultimaColumnaEtiqueta; i++) {
            escribir(filaPie, i, "", estilos.primeraColumna);
        }
        combinarConBorde(sheet, fila, 0, ultimaColumnaEtiqueta);

        int primeraColumnaValor = ultimaColumnaEtiqueta + 1;
        CellStyle estiloValor = centrarValor ? estilos.datoCentrado : estilos.datoAjustado;
        escribir(filaPie, primeraColumnaValor, valor != null ? valor : "", estiloValor);
        for (int i = primeraColumnaValor + 1; i <= ultimaColumnaValor; i++) {
            escribir(filaPie, i, "", estiloValor);
        }
        combinarConBorde(sheet, fila, primeraColumnaValor, ultimaColumnaValor);

        return fila + 1;
    }

    private void combinarConBorde(Sheet sheet, int fila, int primeraColumna, int ultimaColumna) {
        CellRangeAddress region = new CellRangeAddress(fila, fila, primeraColumna, ultimaColumna);
        sheet.addMergedRegion(region);
        RegionUtil.setBorderTop(BorderStyle.THIN, region, sheet);
        RegionUtil.setBorderBottom(BorderStyle.THIN, region, sheet);
        RegionUtil.setBorderLeft(BorderStyle.THIN, region, sheet);
        RegionUtil.setBorderRight(BorderStyle.THIN, region, sheet);
    }

    private void combinarVerticalConBorde(Sheet sheet, int primeraFila, int ultimaFila, int columna) {
        if (ultimaFila <= primeraFila) {
            return;
        }
        CellRangeAddress region = new CellRangeAddress(primeraFila, ultimaFila, columna, columna);
        sheet.addMergedRegion(region);
        RegionUtil.setBorderTop(BorderStyle.THIN, region, sheet);
        RegionUtil.setBorderBottom(BorderStyle.THIN, region, sheet);
        RegionUtil.setBorderLeft(BorderStyle.THIN, region, sheet);
        RegionUtil.setBorderRight(BorderStyle.THIN, region, sheet);
    }

    private void escribir(Row fila, int columna, String valor, CellStyle estilo) {
        Cell celda = fila.createCell(columna);
        celda.setCellValue(valor != null ? valor : "");
        celda.setCellStyle(estilo);
    }

    /** Formato post-grabación: NOLS en lugar de NLS (1LS, 2NOLS, …). */
    private String nivelCortoPost(Pregunta pregunta) {
        if (pregunta == null || pregunta.getNivel() == null) {
            return "";
        }
        String nombre = pregunta.getNivel().name().replace("_", "");
        return nombre.replace("NLS", "NOLS");
    }

    private int excelWidth(double width) {
        return (int) Math.round(width * 256);
    }

    private void configurarPagina(Sheet sheet, String tituloCabecera, String nombreJornada) {
        PrintSetup ps = sheet.getPrintSetup();
        ps.setLandscape(true);
        sheet.setFitToPage(true);
        ps.setFitWidth((short) 1);
        ps.setFitHeight((short) 0);
        sheet.setMargin(Sheet.LeftMargin, 0.25);
        sheet.setMargin(Sheet.RightMargin, 0.25);
        sheet.setMargin(Sheet.TopMargin, 0.5);
        sheet.setMargin(Sheet.BottomMargin, 0.5);
        Header header = sheet.getHeader();
        header.setCenter(tituloCabecera);
        Footer footer = sheet.getFooter();
        footer.setCenter(formatearPieJornada(nombreJornada));
        footer.setRight("Página &P de &N");
    }

    private String formatearPieJornada(String nombreJornada) {
        String nombre = (nombreJornada == null || nombreJornada.trim().isEmpty())
                ? "Jornada"
                : nombreJornada.trim().replace("&", "&&");
        return "&K808080&09" + nombre + " - LSNLS";
    }

    /** Los estilos se crean una vez por libro: Excel tiene un tope de 64.000. */
    private static final class Estilos {
        private final CellStyle cabecera;
        private final CellStyle primeraColumna;
        private final CellStyle primeraColumnaCentrada;
        private final CellStyle valoracionGuionista;
        private final CellStyle datoPlano;
        private final CellStyle datoAjustado;
        private final CellStyle datoCentrado;
        private final CellStyle tituloPlantilla;
        private final CellStyle bloquePlantilla;
        private final CellStyle cabeceraPlantilla;
        private final CellStyle etiquetaPiePlantilla;
        private final CellStyle datoPlantilla;

        private Estilos(XSSFWorkbook workbook) {
            this.cabecera = crearCabecera(workbook);
            this.primeraColumna = crearPrimeraColumna(workbook, HorizontalAlignment.LEFT, IndexedColors.WHITE);
            this.primeraColumnaCentrada = crearPrimeraColumna(workbook, HorizontalAlignment.CENTER, IndexedColors.WHITE);
            this.valoracionGuionista = crearPrimeraColumna(workbook, HorizontalAlignment.CENTER, IndexedColors.RED);
            this.datoPlano = crearDato(workbook, false, false);
            this.datoAjustado = crearDato(workbook, true, false);
            this.datoCentrado = crearDato(workbook, true, true);
            this.tituloPlantilla = crearEstiloColor(workbook, COLOR_TITULO_PLANTILLA, true, (short) 16,
                    HorizontalAlignment.CENTER, false);
            this.bloquePlantilla = crearEstiloColor(workbook, COLOR_BLOQUE_PLANTILLA, true, (short) 12,
                    HorizontalAlignment.LEFT, false);
            this.cabeceraPlantilla = crearEstiloColor(workbook, COLOR_CABECERA_PLANTILLA, true, (short) 10,
                    HorizontalAlignment.CENTER, false);
            this.etiquetaPiePlantilla = crearEstiloColor(workbook, COLOR_CABECERA_PLANTILLA, true, (short) 10,
                    HorizontalAlignment.CENTER, false);
            this.datoPlantilla = crearDato(workbook, true, false);
        }

        private static CellStyle crearCabecera(Workbook workbook) {
            CellStyle estilo = workbook.createCellStyle();
            Font fuente = workbook.createFont();
            fuente.setBold(true);
            fuente.setFontHeightInPoints((short) 10);
            fuente.setColor(IndexedColors.WHITE.getIndex());
            estilo.setFont(fuente);
            estilo.setAlignment(HorizontalAlignment.CENTER);
            estilo.setVerticalAlignment(VerticalAlignment.CENTER);
            estilo.setFillForegroundColor(IndexedColors.GREY_80_PERCENT.getIndex());
            estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            aplicarBordes(estilo);
            return estilo;
        }

        private static CellStyle crearPrimeraColumna(Workbook workbook, HorizontalAlignment alineacion,
                                                     IndexedColors colorTexto) {
            CellStyle estilo = workbook.createCellStyle();
            Font fuente = workbook.createFont();
            fuente.setBold(true);
            fuente.setColor(colorTexto.getIndex());
            estilo.setFont(fuente);
            estilo.setAlignment(alineacion);
            estilo.setVerticalAlignment(VerticalAlignment.CENTER);
            estilo.setFillForegroundColor(IndexedColors.GREY_80_PERCENT.getIndex());
            estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            estilo.setWrapText(true);
            aplicarBordes(estilo);
            return estilo;
        }

        private static CellStyle crearDato(Workbook workbook, boolean ajustar, boolean centrar) {
            CellStyle estilo = workbook.createCellStyle();
            estilo.setAlignment(centrar ? HorizontalAlignment.CENTER : HorizontalAlignment.LEFT);
            estilo.setVerticalAlignment(centrar ? VerticalAlignment.CENTER : VerticalAlignment.TOP);
            estilo.setWrapText(ajustar);
            aplicarBordes(estilo);
            return estilo;
        }

        private static CellStyle crearEstiloColor(XSSFWorkbook workbook, byte[] rgb, boolean negrita,
                                                  short tamanio, HorizontalAlignment alineacion,
                                                  boolean wrap) {
            XSSFCellStyle estilo = workbook.createCellStyle();
            XSSFFont fuente = workbook.createFont();
            fuente.setBold(negrita);
            fuente.setFontHeightInPoints(tamanio);
            estilo.setFont(fuente);
            estilo.setAlignment(alineacion);
            estilo.setVerticalAlignment(VerticalAlignment.CENTER);
            estilo.setWrapText(wrap);
            estilo.setFillForegroundColor(new XSSFColor(rgb, new DefaultIndexedColorMap()));
            estilo.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            aplicarBordes(estilo);
            return estilo;
        }

        private static void aplicarBordes(CellStyle estilo) {
            estilo.setBorderTop(BorderStyle.THIN);
            estilo.setBorderBottom(BorderStyle.THIN);
            estilo.setBorderLeft(BorderStyle.THIN);
            estilo.setBorderRight(BorderStyle.THIN);
        }
    }
}
