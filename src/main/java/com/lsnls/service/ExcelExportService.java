package com.lsnls.service;

import com.lsnls.entity.*;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.ss.util.RegionUtil;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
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
 * Antes de completar: copia {@code /excel/PLANTILLA_JORNADAS_PARA_BBDD.xlsx}
 * (hojas CUESTIONARIOS/COMBOS ADJUDICADOS; layout, estilos, merges y saltos
 * intactos) y solo sobrescribe IDs, preguntas, limpia el pie y escribe notas
 * de dirección en la fila NOTAS DIRECCIÓN (NOTAS GUION queda vacía).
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

    /** Recurso classpath con la plantilla pre-completada. */
    public static final String PLANTILLA_RESOURCE = "/excel/PLANTILLA_JORNADAS_PARA_BBDD.xlsx";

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
        /** REC P1–P5 (índice 0..4) para la columna REC del bloque post-grabación. */
        public final String[] recs;

        public DatosPieBloque(String concursante, String resultado, String grabacion, String notasGuion) {
            this(concursante, resultado, grabacion, notasGuion, null, null, null, null, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String nombreHoja) {
            this(concursante, resultado, grabacion, notasGuion, null, null, nombreHoja, null, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String nombreHoja, Pregunta preguntaMultiplicadora) {
            this(concursante, resultado, grabacion, notasGuion, null, null, nombreHoja,
                    preguntaMultiplicadora, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora) {
            this(concursante, resultado, grabacion, notasGuion, null, valoracionGuionista,
                    nombreHoja, preguntaMultiplicadora, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String notasDireccion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora) {
            this(concursante, resultado, grabacion, notasGuion, notasDireccion, valoracionGuionista,
                    nombreHoja, preguntaMultiplicadora, null, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String notasDireccion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora, Long idCombo) {
            this(concursante, resultado, grabacion, notasGuion, notasDireccion, valoracionGuionista,
                    nombreHoja, preguntaMultiplicadora, idCombo, null);
        }

        public DatosPieBloque(String concursante, String resultado, String grabacion,
                              String notasGuion, String notasDireccion, String valoracionGuionista,
                              String nombreHoja, Pregunta preguntaMultiplicadora, Long idCombo,
                              String[] recs) {
            this.concursante = concursante;
            this.resultado = resultado;
            this.grabacion = grabacion;
            this.notasGuion = notasGuion;
            this.notasDireccion = notasDireccion;
            this.valoracionGuionista = valoracionGuionista;
            this.nombreHoja = nombreHoja;
            this.preguntaMultiplicadora = preguntaMultiplicadora;
            this.idCombo = idCombo;
            this.recs = normalizarRecs(recs);
        }

        public String recEn(int indice) {
            if (recs == null || indice < 0 || indice >= recs.length || recs[indice] == null) {
                return "";
            }
            return recs[indice];
        }

        private static String[] normalizarRecs(String[] origen) {
            String[] out = new String[FILAS_PREGUNTA_CUESTIONARIO_POST];
            if (origen == null) {
                return out;
            }
            for (int i = 0; i < Math.min(out.length, origen.length); i++) {
                out[i] = origen[i];
            }
            return out;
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
    /** Misma altura que CONCURSANTE/RESULTADO/GRABACIÓN; NOTAS GUION sigue alta. */
    private static final float ALTO_NOTAS_DIRECCION_CUESTIONARIO = 33f;
    private static final float ALTO_NOTAS_CUESTIONARIO = 216f;

    // ---- Índices 0-based de la plantilla BBDD (no se recrea; solo se rellena) ----
    private static final String HOJA_CUESTIONARIOS = "CUESTIONARIOS ADJUDICADOS";
    private static final String HOJA_COMBOS = "COMBOS ADJUDICADOS";
    /** Texto de muestra antiguo; se sustituye si aparece en cabecera/pie. */
    private static final String JORNADA_MUESTRA_PLANTILLA = "Jornada 2";
    /** La plantilla definitiva trae 6 bloques por hoja (1 por slot). */
    private static final int BLOQUES_CUEST_PLANTILLA = 6;
    private static final int BLOQUES_COMBO_PLANTILLA = 6;
    private static final int FILA_PRIMER_BLOQUE_CUEST = 0;
    /** Cabecera + 4 preguntas + fila vacía + 5 filas de pie. */
    private static final int PASO_BLOQUE_CUEST = 11;
    private static final int FILA_PRIMER_BLOQUE_COMBO = 0;
    /** Cabecera + 3 preguntas + 5 filas de pie. */
    private static final int PASO_BLOQUE_COMBO = 9;
    private static final int OFF_PRIMERA_PREGUNTA = 1;
    /** Solo las 4 preguntas del cuestionario; la fila intermedia queda vacía. */
    private static final int FILAS_PREGUNTA_CUEST_PLANTILLA = 4;
    private static final int OFF_PIE_INICIO_CUEST = 6;
    private static final int OFF_PIE_INICIO_COMBO = 4;
    /** CONCURSANTE, RESULTADO, GRABACIÓN, NOTAS DIRECCIÓN, NOTAS GUION. */
    private static final int FILAS_PIE_PLANTILLA = 5;
    private static final int OFF_NOTAS_DIRECCION_CUEST = 9;
    private static final int OFF_NOTAS_DIRECCION_COMBO = 7;
    /** Última fila de pie del bloque: NOTAS GUION. */
    private static final int OFF_NOTAS_GUION_CUEST = 10;
    private static final int OFF_NOTAS_GUION_COMBO = 8;
    /** Alto NOTAS GUION (cuestionarios) en plantilla Excel: 164,40 pt. */
    private static final float ALTO_NOTAS_GUION_CUEST_PLANTILLA = 164.40f;
    /** Alto NOTAS GUION (combos) en plantilla Excel: 202,8 pt. */
    private static final float ALTO_NOTAS_GUION_COMBO_PLANTILLA = 202.8f;
    private static final int COL_ID_BLOQUE = 0;
    private static final int COL_NIVEL_CUEST = 2;
    private static final int COL_PREGUNTA_CUEST = 3;
    private static final int COL_RESPUESTA_CUEST = 4;
    private static final int COL_DATOS_EXTRA_CUEST = 5;
    private static final int COL_REC_CUEST = 6;
    private static final int COL_VALOR_PIE_CUEST = 3;
    private static final int COL_TIPO_COMBO = 2;
    private static final int COL_FAC_COMBO = 3;
    private static final int COL_NIVEL_COMBO = 4;
    private static final int COL_PREGUNTA_COMBO = 5;
    private static final int COL_RESPUESTA_COMBO = 6;
    private static final int COL_DATOS_EXTRA_COMBO = 7;
    private static final int COL_REC_COMBO = 8;
    private static final int COL_VALOR_PIE_COMBO = 5;

    /** Post-grabación: márgenes visuales 1,3/0,8 cm en pulgadas. */
    private static final double CM_A_PULGADAS = 1.0 / 2.54;
    private static final double MARGEN_CM_SUPERIOR = 1.3;
    private static final double MARGEN_CM_INFERIOR = 1.3;
    private static final double MARGEN_CM_IZQUIERDO = 0.8;
    private static final double MARGEN_CM_DERECHO = 0.8;
    private static final double MARGEN_CM_ENCABEZADO = 0.8;
    private static final double MARGEN_CM_PIE = 0.8;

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

        if (porConcursante) {
            try (XSSFWorkbook workbook = new XSSFWorkbook()) {
                Estilos estilos = new Estilos(workbook);
                crearHojasPorConcursante(workbook, jornada, estilos, pieCuestionarios);
                return escribirLibro(workbook);
            }
        }

        try (InputStream plantilla = abrirPlantilla();
             Workbook workbook = WorkbookFactory.create(plantilla)) {
            Sheet hojaCuestionarios = workbook.getSheet(HOJA_CUESTIONARIOS);
            Sheet hojaCombos = workbook.getSheet(HOJA_COMBOS);
            if (hojaCuestionarios == null || hojaCombos == null) {
                throw new IOException("La plantilla no contiene las hojas "
                        + HOJA_CUESTIONARIOS + "/" + HOJA_COMBOS);
            }
            rellenarHojaCuestionarios(hojaCuestionarios, jornada);
            rellenarHojaCombos(hojaCombos, jornada, ancestros);
            return escribirLibro(workbook);
        }
    }

    private static InputStream abrirPlantilla() throws IOException {
        InputStream in = ExcelExportService.class.getResourceAsStream(PLANTILLA_RESOURCE);
        if (in == null) {
            throw new IOException("No se encuentra la plantilla en el classpath: " + PLANTILLA_RESOURCE);
        }
        return in;
    }

    private static byte[] escribirLibro(Workbook workbook) throws IOException {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        workbook.write(outputStream);
        return outputStream.toByteArray();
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

    private void rellenarHojaCuestionarios(Sheet sheet, Jornada jornada) {
        actualizarCabeceraPieImpresion(sheet, jornada, "CUESTIONARIOS");
        List<Cuestionario> slots = jornada.getCuestionariosPorSlot();
        for (int i = 0; i < BLOQUES_CUEST_PLANTILLA; i++) {
            int filaBloque = FILA_PRIMER_BLOQUE_CUEST + i * PASO_BLOQUE_CUEST;
            Cuestionario cuestionario = i < slots.size() ? slots.get(i) : null;
            rellenarBloqueCuestionario(sheet, filaBloque, cuestionario);
        }
    }

    private void rellenarHojaCombos(Sheet sheet, Jornada jornada, Map<Long, String> ancestros) {
        actualizarCabeceraPieImpresion(sheet, jornada, "COMBOS");
        List<Combo> slots = jornada.getCombosPorSlot();
        for (int i = 0; i < BLOQUES_COMBO_PLANTILLA; i++) {
            int filaBloque = FILA_PRIMER_BLOQUE_COMBO + i * PASO_BLOQUE_COMBO;
            Combo combo = i < slots.size() ? slots.get(i) : null;
            rellenarBloqueCombo(sheet, filaBloque, combo, ancestros);
        }
    }

    /**
     * Pone el nombre real de la jornada en cabecera de impresión.
     * Si la plantilla aún lleva el texto de muestra {@code Jornada 2}, lo sustituye;
     * si no, fija {@code prefijo - nombre}.
     */
    private void actualizarCabeceraPieImpresion(Sheet sheet, Jornada jornada, String prefijoCabecera) {
        String nombre = escaparTextoImpresion(nombreJornadaODefault(jornada));
        String cabeceraFija = prefijoCabecera + " - " + nombre;
        if (sheet instanceof XSSFSheet) {
            XSSFSheet xs = (XSSFSheet) sheet;
            aplicarCabeceraImpresion(xs.getOddHeader(), nombre, cabeceraFija);
            aplicarCabeceraImpresion(xs.getEvenHeader(), nombre, cabeceraFija);
            aplicarCabeceraImpresion(xs.getFirstHeader(), nombre, cabeceraFija);
            sustituirJornadaMuestraEnFooter(xs.getOddFooter(), nombre);
            sustituirJornadaMuestraEnFooter(xs.getEvenFooter(), nombre);
            sustituirJornadaMuestraEnFooter(xs.getFirstFooter(), nombre);
        } else {
            aplicarCabeceraImpresion(sheet.getHeader(), nombre, cabeceraFija);
            sustituirJornadaMuestraEnFooter(sheet.getFooter(), nombre);
        }
    }

    private static void aplicarCabeceraImpresion(Header header, String nombre, String cabeceraFija) {
        if (header == null) {
            return;
        }
        if (contieneJornadaMuestra(header.getLeft())
                || contieneJornadaMuestra(header.getCenter())
                || contieneJornadaMuestra(header.getRight())) {
            sustituirJornadaMuestraEnHeader(header, nombre);
            return;
        }
        header.setCenter(cabeceraFija);
    }

    private static void sustituirJornadaMuestraEnHeader(Header header, String nombre) {
        if (header == null) {
            return;
        }
        String left = header.getLeft();
        String center = header.getCenter();
        String right = header.getRight();
        if (!contieneJornadaMuestra(left) && !contieneJornadaMuestra(center) && !contieneJornadaMuestra(right)) {
            return;
        }
        if (contieneJornadaMuestra(left)) {
            header.setLeft(sustituirJornadaMuestra(left, nombre));
        }
        if (contieneJornadaMuestra(center)) {
            header.setCenter(sustituirJornadaMuestra(center, nombre));
        }
        if (contieneJornadaMuestra(right)) {
            header.setRight(sustituirJornadaMuestra(right, nombre));
        }
    }

    private static void sustituirJornadaMuestraEnFooter(Footer footer, String nombre) {
        if (footer == null) {
            return;
        }
        String left = footer.getLeft();
        String center = footer.getCenter();
        String right = footer.getRight();
        if (!contieneJornadaMuestra(left) && !contieneJornadaMuestra(center) && !contieneJornadaMuestra(right)) {
            return;
        }
        if (contieneJornadaMuestra(left)) {
            footer.setLeft(sustituirJornadaMuestra(left, nombre));
        }
        if (contieneJornadaMuestra(center)) {
            footer.setCenter(sustituirJornadaMuestra(center, nombre));
        }
        if (contieneJornadaMuestra(right)) {
            footer.setRight(sustituirJornadaMuestra(right, nombre));
        }
    }

    private static boolean contieneJornadaMuestra(String texto) {
        return texto != null && texto.contains(JORNADA_MUESTRA_PLANTILLA);
    }

    static String sustituirJornadaMuestra(String texto, String nombre) {
        if (texto == null || texto.isEmpty() || !texto.contains(JORNADA_MUESTRA_PLANTILLA)) {
            return texto;
        }
        return texto.replace(JORNADA_MUESTRA_PLANTILLA, nombre);
    }

    private static String nombreJornadaODefault(Jornada jornada) {
        String nombre = textoOVacio(jornada.getNombre());
        return nombre.isEmpty() ? "Jornada" : nombre;
    }

    /** Excel interpreta {@code &} en cabecera/pie; hay que duplicarlo. */
    private static String escaparTextoImpresion(String texto) {
        return texto.replace("&", "&&");
    }

    private void rellenarBloqueCuestionario(Sheet sheet, int filaBloque, Cuestionario cuestionario) {
        // Conserva la fila de cabecera del bloque (CUEST / NIVEL / …).
        String idTexto = cuestionario != null && cuestionario.getId() != null
                ? String.valueOf(cuestionario.getId()) : "";
        List<PreguntaCuestionario> preguntas = cuestionario != null
                ? preguntasOrdenadasPorNivel(cuestionario) : Collections.emptyList();

        for (int i = 0; i < FILAS_PREGUNTA_CUEST_PLANTILLA; i++) {
            int fila = filaBloque + OFF_PRIMERA_PREGUNTA + i;
            PreguntaCuestionario pc = i < Math.min(PREGUNTAS_CUESTIONARIO, preguntas.size())
                    ? preguntas.get(i) : null;
            Pregunta pregunta = pc != null ? pc.getPregunta() : null;
            setCelda(sheet, fila, COL_ID_BLOQUE, i == 0 ? idTexto : "");
            setCelda(sheet, fila, COL_NIVEL_CUEST, nivelCortoPlantilla(pregunta));
            setCelda(sheet, fila, COL_PREGUNTA_CUEST,
                    pregunta != null ? textoOVacio(pregunta.getPregunta()) : "");
            setCelda(sheet, fila, COL_RESPUESTA_CUEST,
                    pregunta != null ? textoOVacio(pregunta.getRespuesta()) : "");
            setCelda(sheet, fila, COL_DATOS_EXTRA_CUEST,
                    pregunta != null ? textoOVacio(pregunta.getDatosExtra()) : "");
            setCelda(sheet, fila, COL_REC_CUEST, "");
        }

        limpiarPiePlantilla(sheet, filaBloque + OFF_PIE_INICIO_CUEST, COL_VALOR_PIE_CUEST);
        // Pre-completada: notas de dirección van en NOTAS DIRECCIÓN; NOTAS GUION queda vacía.
        String notasDireccion = cuestionario != null ? cuestionario.getNotasDireccion() : null;
        setCeldaAlineada(sheet, filaBloque + OFF_NOTAS_DIRECCION_CUEST, COL_VALOR_PIE_CUEST,
                textoOVacio(notasDireccion), HorizontalAlignment.LEFT);
        setAltoFila(sheet, filaBloque + OFF_NOTAS_GUION_CUEST, ALTO_NOTAS_GUION_CUEST_PLANTILLA);
    }

    private void rellenarBloqueCombo(Sheet sheet, int filaBloque, Combo combo,
                                    Map<Long, String> ancestros) {
        String idTexto = etiquetaIdComboPlantilla(combo, ancestros);
        String tipo = combo != null && combo.getTipo() != null ? combo.getTipo().name() : "";
        List<PreguntaCombo> preguntas = combo != null
                ? preguntasOrdenadasPorFactor(combo) : Collections.emptyList();

        for (int i = 0; i < PREGUNTAS_COMBO; i++) {
            int fila = filaBloque + OFF_PRIMERA_PREGUNTA + i;
            PreguntaCombo pc = i < preguntas.size() ? preguntas.get(i) : null;
            Pregunta pregunta = pc != null ? pc.getPregunta() : null;
            setCelda(sheet, fila, COL_ID_BLOQUE, i == 0 ? idTexto : "");
            setCelda(sheet, fila, COL_TIPO_COMBO, tipo);
            setCelda(sheet, fila, COL_FAC_COMBO, pc != null ? factorCorto(pc) : "");
            setCelda(sheet, fila, COL_NIVEL_COMBO, nivelCortoPlantilla(pregunta));
            setCelda(sheet, fila, COL_PREGUNTA_COMBO,
                    pregunta != null ? textoOVacio(pregunta.getPregunta()) : "");
            setCelda(sheet, fila, COL_RESPUESTA_COMBO,
                    pregunta != null ? textoOVacio(pregunta.getRespuesta()) : "");
            setCelda(sheet, fila, COL_DATOS_EXTRA_COMBO,
                    pregunta != null ? textoOVacio(pregunta.getDatosExtra()) : "");
            setCelda(sheet, fila, COL_REC_COMBO, "");
        }

        limpiarPiePlantilla(sheet, filaBloque + OFF_PIE_INICIO_COMBO, COL_VALOR_PIE_COMBO);
        String notasDireccion = combo != null ? combo.getNotasDireccion() : null;
        setCeldaAlineada(sheet, filaBloque + OFF_NOTAS_DIRECCION_COMBO, COL_VALOR_PIE_COMBO,
                textoOVacio(notasDireccion), HorizontalAlignment.LEFT);
        setAltoFila(sheet, filaBloque + OFF_NOTAS_GUION_COMBO, ALTO_NOTAS_GUION_COMBO_PLANTILLA);
    }

    /** Vacía los valores del pie, dejando etiquetas y merges de la plantilla. */
    private void limpiarPiePlantilla(Sheet sheet, int filaInicioPie, int colValor) {
        for (int i = 0; i < FILAS_PIE_PLANTILLA; i++) {
            setCelda(sheet, filaInicioPie + i, colValor, "");
        }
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

    /** Conserva el estilo de la celda existente en la plantilla. */
    private void setCelda(Sheet sheet, int filaIdx, int colIdx, String valor) {
        Cell cell = celdaPlantilla(sheet, filaIdx, colIdx);
        cell.setCellValue(valor != null ? valor : "");
    }

    /**
     * Como {@link #setCelda}, pero clona el estilo de plantilla y cambia solo la
     * alineación horizontal (relleno, bordes y fuente se mantienen).
     */
    private void setCeldaAlineada(Sheet sheet, int filaIdx, int colIdx, String valor,
                                  HorizontalAlignment alineacion) {
        Cell cell = celdaPlantilla(sheet, filaIdx, colIdx);
        cell.setCellValue(valor != null ? valor : "");
        CellStyle original = cell.getCellStyle();
        if (original != null && original.getAlignment() == alineacion) {
            return;
        }
        CellStyle nuevo = sheet.getWorkbook().createCellStyle();
        if (original != null) {
            nuevo.cloneStyleFrom(original);
        }
        nuevo.setAlignment(alineacion);
        cell.setCellStyle(nuevo);
    }

    private Cell celdaPlantilla(Sheet sheet, int filaIdx, int colIdx) {
        Row row = sheet.getRow(filaIdx);
        if (row == null) {
            row = sheet.createRow(filaIdx);
        }
        Cell cell = row.getCell(colIdx);
        if (cell == null) {
            cell = row.createCell(colIdx);
        }
        return cell;
    }

    private void setAltoFila(Sheet sheet, int filaIdx, float altoPuntos) {
        Row row = sheet.getRow(filaIdx);
        if (row == null) {
            row = sheet.createRow(filaIdx);
        }
        row.setHeightInPoints(altoPuntos);
    }

    /** Plantilla BBDD adjudicatarios: 1LS, 2NOLS, 3LS, 4NOLS (NLS→NOLS). */
    private String nivelCortoPlantilla(Pregunta pregunta) {
        return nivelCortoPost(pregunta);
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
            // REC: wrapText para conservar saltos de línea en celdas multilínea
            escribir(fila, 5, pie != null ? pie.recEn(i) : "", estilos.datoAjustado);
        }
        combinarVerticalConBorde(sheet, filaInicioValoracion, filaInicioValoracion + 2, 0);

        filaActual = crearFilaPie(sheet, filaActual, "CONCURSANTE",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_PIE_CUESTIONARIO, estilos,
                pie != null ? pie.concursante : null, HorizontalAlignment.CENTER);
        filaActual = crearFilaPie(sheet, filaActual, "RESULTADO",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_PIE_CUESTIONARIO, estilos,
                pie != null ? pie.resultado : null, HorizontalAlignment.CENTER);
        filaActual = crearFilaPie(sheet, filaActual, "GRABACIÓN",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_PIE_CUESTIONARIO, estilos,
                pie != null ? pie.grabacion : null, HorizontalAlignment.CENTER);
        filaActual = crearFilaPie(sheet, filaActual, "NOTAS DIRECCIÓN",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_NOTAS_DIRECCION_CUESTIONARIO, estilos,
                pie != null ? pie.notasDireccion : null, HorizontalAlignment.LEFT);
        filaActual = crearFilaPie(sheet, filaActual, "NOTAS GUION",
                ULTIMA_COL_ETIQUETA_PIE_CUEST_POST, ULTIMA_COL_CUEST_POST, ALTO_NOTAS_CUESTIONARIO, estilos,
                pie != null ? pie.notasGuion : null, HorizontalAlignment.LEFT);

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
                             HorizontalAlignment alineacionValor) {
        Row filaPie = sheet.createRow(fila);
        filaPie.setHeightInPoints(alto);

        escribir(filaPie, 0, etiqueta, estilos.primeraColumna);
        for (int i = 1; i <= ultimaColumnaEtiqueta; i++) {
            escribir(filaPie, i, "", estilos.primeraColumna);
        }
        combinarConBorde(sheet, fila, 0, ultimaColumnaEtiqueta);

        int primeraColumnaValor = ultimaColumnaEtiqueta + 1;
        CellStyle estiloValor = estilos.dato(alineacionValor);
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

    /**
     * Post-grabación: una pestaña = un concursante → A4 y ajustar a 1×1.
     */
    private void configurarPagina(Sheet sheet, String tituloCabecera, String nombreJornada) {
        PrintSetup ps = sheet.getPrintSetup();
        ps.setLandscape(true);
        ps.setPaperSize(PrintSetup.A4_PAPERSIZE);
        sheet.setFitToPage(true);
        sheet.setAutobreaks(true);
        ps.setFitWidth((short) 1);
        ps.setFitHeight((short) 1);
        sheet.setMargin(Sheet.TopMargin, cmAPulgadas(MARGEN_CM_SUPERIOR));
        sheet.setMargin(Sheet.BottomMargin, cmAPulgadas(MARGEN_CM_INFERIOR));
        sheet.setMargin(Sheet.LeftMargin, cmAPulgadas(MARGEN_CM_IZQUIERDO));
        sheet.setMargin(Sheet.RightMargin, cmAPulgadas(MARGEN_CM_DERECHO));
        sheet.setMargin(Sheet.HeaderMargin, cmAPulgadas(MARGEN_CM_ENCABEZADO));
        sheet.setMargin(Sheet.FooterMargin, cmAPulgadas(MARGEN_CM_PIE));
        sheet.setHorizontallyCenter(false);
        sheet.setVerticallyCenter(false);
        sheet.getHeader().setCenter(tituloCabecera);
        Footer footer = sheet.getFooter();
        footer.setCenter(formatearPieJornada(nombreJornada));
        footer.setRight("Página &P de &N");
    }

    /** Convierte centímetros del diálogo de Excel a pulgadas (unidad de {@link Sheet#setMargin}). */
    static double cmAPulgadas(double cm) {
        return cm * CM_A_PULGADAS;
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
        private final CellStyle datoDerecha;

        private Estilos(XSSFWorkbook workbook) {
            this.cabecera = crearCabecera(workbook);
            this.primeraColumna = crearPrimeraColumna(workbook, HorizontalAlignment.LEFT, IndexedColors.WHITE);
            this.primeraColumnaCentrada = crearPrimeraColumna(workbook, HorizontalAlignment.CENTER, IndexedColors.WHITE);
            this.valoracionGuionista = crearPrimeraColumna(workbook, HorizontalAlignment.CENTER, IndexedColors.RED);
            this.datoPlano = crearDato(workbook, false, HorizontalAlignment.LEFT);
            this.datoAjustado = crearDato(workbook, true, HorizontalAlignment.LEFT);
            this.datoCentrado = crearDato(workbook, true, HorizontalAlignment.CENTER);
            this.datoDerecha = crearDato(workbook, true, HorizontalAlignment.RIGHT);
        }

        private CellStyle dato(HorizontalAlignment alineacion) {
            if (alineacion == HorizontalAlignment.CENTER) {
                return datoCentrado;
            }
            if (alineacion == HorizontalAlignment.RIGHT) {
                return datoDerecha;
            }
            return datoAjustado;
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

        private static CellStyle crearDato(Workbook workbook, boolean ajustar,
                                           HorizontalAlignment horizontal) {
            CellStyle estilo = workbook.createCellStyle();
            estilo.setAlignment(horizontal);
            estilo.setVerticalAlignment(horizontal == HorizontalAlignment.CENTER
                    ? VerticalAlignment.CENTER : VerticalAlignment.TOP);
            estilo.setWrapText(ajustar);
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
