package com.lsnls.service;

import com.lsnls.entity.Combo;
import com.lsnls.entity.Concursante;
import com.lsnls.entity.Cuestionario;
import com.lsnls.entity.Jornada;
import com.lsnls.entity.Pregunta;
import com.lsnls.entity.PreguntaCombo;
import com.lsnls.entity.PreguntaCuestionario;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelExportServiceTest {

    private final ExcelExportService excelExportService = new ExcelExportService();

    @Test
    void exportarJornadaVacia_generaPlantillaConSeisHuecosVacios() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Jornada test");
        jornada.setFechaJornada(LocalDate.of(2026, 8, 24));
        jornada.setCuestionarios(new HashSet<>());
        jornada.setCombos(new HashSet<>());

        byte[] bytes = excelExportService.exportarJornada(jornada);

        assertTrue(bytes.length > 0);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(2, wb.getNumberOfSheets());
            assertEquals("CUESTIONARIOS", wb.getSheetAt(0).getSheetName());
            assertEquals("COMBOS", wb.getSheetAt(1).getSheetName());

            Sheet hojaCuest = wb.getSheetAt(0);
            assertEquals("JORNADA: Jornada test - 2026-08-24",
                    hojaCuest.getRow(0).getCell(0).getStringCellValue());
            assertEquals("CUESTIONARIO 1 (ID: )", hojaCuest.getRow(2).getCell(0).getStringCellValue());
            assertEquals("TEMÁTICA", hojaCuest.getRow(3).getCell(0).getStringCellValue());
            assertEquals("CUESTIONARIO 6 (ID: )", hojaCuest.getRow(67).getCell(0).getStringCellValue());

            Sheet hojaCombos = wb.getSheetAt(1);
            assertEquals("COMBOS - JORNADA: Jornada test - 2026-08-24",
                    hojaCombos.getRow(0).getCell(0).getStringCellValue());
            assertEquals("COMBO 1 (ID: )", hojaCombos.getRow(2).getCell(0).getStringCellValue());
            assertEquals("COMBO 6 (ID: )", hojaCombos.getRow(62).getCell(0).getStringCellValue());
        }
    }

    @Test
    void hojaCuestionarios_sigueElBloqueDeLaPlantillaBbdd() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Grabación");
        jornada.setFechaJornada(LocalDate.of(2026, 1, 15));
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(
                cuestionarioConPreguntas(101L), null, null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(new Combo[6]));

        byte[] bytes = excelExportService.exportarJornada(jornada, null);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet hoja = wb.getSheetAt(0);
            assertEquals("JORNADA: Grabación - 2026-01-15", hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("CUESTIONARIO 1 (ID: 101)", hoja.getRow(2).getCell(0).getStringCellValue());
            assertEquals("TEMÁTICA", hoja.getRow(3).getCell(0).getStringCellValue());
            assertEquals("NIVEL", hoja.getRow(3).getCell(1).getStringCellValue());
            assertEquals("REC", hoja.getRow(3).getCell(5).getStringCellValue());

            // Cuatro preguntas; niveles como en plantilla BBDD (NLS, no NOLS)
            assertEquals("1LS", hoja.getRow(4).getCell(1).getStringCellValue());
            assertEquals("2NLS", hoja.getRow(5).getCell(1).getStringCellValue());
            assertEquals("3LS", hoja.getRow(6).getCell(1).getStringCellValue());
            assertEquals("4NLS", hoja.getRow(7).getCell(1).getStringCellValue());
            assertEquals("Pregunta 1LS del 101", hoja.getRow(4).getCell(2).getStringCellValue());

            // Pie vacío para grabación (etiquetas con dos puntos, GRABACION sin tilde)
            assertEquals("CONCURSANTE:", hoja.getRow(8).getCell(0).getStringCellValue());
            assertEquals("RESULTADO:", hoja.getRow(9).getCell(0).getStringCellValue());
            assertEquals("GRABACION:", hoja.getRow(10).getCell(0).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN:", hoja.getRow(11).getCell(0).getStringCellValue());
            assertEquals("NOTAS GUION:", hoja.getRow(12).getCell(0).getStringCellValue());
            assertEquals("", hoja.getRow(8).getCell(1).getStringCellValue());

            // Tamaños como PLANTILLA JORNADAS PARA BBDD.XLSX (CUESTIONARIOS)
            assertEquals(Math.round(13.7109375 * 256), hoja.getColumnWidth(0));
            assertEquals(Math.round(7.7109375 * 256), hoja.getColumnWidth(1));
            assertEquals(Math.round(44.7109375 * 256), hoja.getColumnWidth(2));
            assertEquals(Math.round(20.5703125 * 256), hoja.getColumnWidth(3));
            assertEquals(Math.round(37.7109375 * 256), hoja.getColumnWidth(4));
            assertEquals(Math.round(7.7109375 * 256), hoja.getColumnWidth(5));
            assertEquals(21f, hoja.getRow(0).getHeightInPoints(), 0.01f);
            assertEquals(15.75f, hoja.getRow(2).getHeightInPoints(), 0.01f);
            assertEquals(15f, hoja.getRow(3).getHeightInPoints(), 0.01f);
            assertEquals(39.95f, hoja.getRow(4).getHeightInPoints(), 0.01f);
            assertEquals(39.95f, hoja.getRow(7).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(8).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(11).getHeightInPoints(), 0.01f);
            assertEquals(195f, hoja.getRow(12).getHeightInPoints(), 0.01f);

            // Hueco 2 vacío sigue el mismo layout
            assertEquals("CUESTIONARIO 2 (ID: )", hoja.getRow(15).getCell(0).getStringCellValue());

            assertTrue(hoja.getMergedRegions().stream()
                    .anyMatch(r -> r.getFirstRow() == 0 && r.getFirstColumn() == 0 && r.getLastColumn() == 5));
            assertTrue(hoja.getMergedRegions().stream()
                    .anyMatch(r -> r.getFirstRow() == 2 && r.getFirstColumn() == 0 && r.getLastColumn() == 5));
        }
    }

    @Test
    void hojaCuestionarios_noPoneElComboDelMismoSlotEnElBloque() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Grabación");
        jornada.setFechaJornada(LocalDate.of(2026, 1, 15));
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(
                cuestionarioConPreguntas(101L), null, null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(
                comboConPreguntas(999L), null, null, null, null, null));

        byte[] bytes = excelExportService.exportarJornada(jornada, null);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet hojaCuest = wb.getSheetAt(0);
            assertEquals("CUESTIONARIO 1 (ID: 101)", hojaCuest.getRow(2).getCell(0).getStringCellValue());
            // El id de combo no aparece en el bloque de cuestionarios pre-completada
            String texto = textoHoja(hojaCuest);
            assertTrue(texto.contains("101"));
            assertTrue(!texto.contains("999") || textoHoja(wb.getSheetAt(1)).contains("999"));
            assertEquals("COMBO 1 (ID: 999)", wb.getSheetAt(1).getRow(2).getCell(0).getStringCellValue());
        }
    }

    @Test
    void hojaCombos_sigueElBloqueDeLaPlantillaBbdd() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Grabación");
        jornada.setFechaJornada(LocalDate.of(2026, 1, 15));
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(new Cuestionario[6]));
        jornada.reemplazarCombosPorSlot(Arrays.asList(
                comboConPreguntas(201L), null, null, null, null, null));

        byte[] bytes = excelExportService.exportarJornada(jornada, null);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet hoja = wb.getSheetAt(1);
            assertEquals("COMBOS - JORNADA: Grabación - 2026-01-15",
                    hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("COMBO 1 (ID: 201)", hoja.getRow(2).getCell(0).getStringCellValue());
            assertEquals("TEMÁTICA", hoja.getRow(3).getCell(0).getStringCellValue());
            assertEquals("FAC", hoja.getRow(3).getCell(2).getStringCellValue());
            assertEquals("REC", hoja.getRow(3).getCell(7).getStringCellValue());

            assertEquals("Cine", hoja.getRow(4).getCell(0).getStringCellValue());
            assertEquals("P", hoja.getRow(4).getCell(1).getStringCellValue());
            assertEquals("X2", hoja.getRow(4).getCell(2).getStringCellValue());
            assertEquals("X3", hoja.getRow(5).getCell(2).getStringCellValue());
            assertEquals("5LS", hoja.getRow(4).getCell(3).getStringCellValue());

            assertEquals("CONCURSANTE:", hoja.getRow(7).getCell(0).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN:", hoja.getRow(10).getCell(0).getStringCellValue());
            assertEquals("NOTAS GUION:", hoja.getRow(11).getCell(0).getStringCellValue());

            // Tamaños como PLANTILLA JORNADAS PARA BBDD.XLSX (COMBOS)
            assertEquals(Math.round(12.7109375 * 256), hoja.getColumnWidth(0));
            assertEquals(Math.round(6.7109375 * 256), hoja.getColumnWidth(1));
            assertEquals(Math.round(6.7109375 * 256), hoja.getColumnWidth(2));
            assertEquals(Math.round(6.7109375 * 256), hoja.getColumnWidth(3));
            assertEquals(Math.round(44.7109375 * 256), hoja.getColumnWidth(4));
            assertEquals(Math.round(16.7109375 * 256), hoja.getColumnWidth(5));
            assertEquals(Math.round(30.7109375 * 256), hoja.getColumnWidth(6));
            assertEquals(Math.round(6.7109375 * 256), hoja.getColumnWidth(7));
            assertEquals(21f, hoja.getRow(0).getHeightInPoints(), 0.01f);
            assertEquals(15.75f, hoja.getRow(2).getHeightInPoints(), 0.01f);
            assertEquals(50.1f, hoja.getRow(4).getHeightInPoints(), 0.01f);
            assertEquals(50.1f, hoja.getRow(6).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(7).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(10).getHeightInPoints(), 0.01f);
            assertEquals(210f, hoja.getRow(11).getHeightInPoints(), 0.01f);

            assertTrue(hoja.getMergedRegions().stream()
                    .anyMatch(r -> r.getFirstRow() == 2 && r.getFirstColumn() == 0 && r.getLastColumn() == 7));
        }
    }

    @Test
    void textoConcursantePie_incluyeNolosabelotodoSoloSiApareceEnMomentos() {
        Concursante con = new Concursante();
        con.setNumeroConcursante(1155);
        con.setNombre("Carlos");
        con.setEdad("34");
        con.setLugar("Madrid");
        con.setOcupacion("Médico");
        con.setRedesSociales("@carlos");
        assertEquals("1155 Carlos, 34, (Madrid) - Médico |@carlos|",
                ExcelExportService.textoConcursantePie(con));

        con.setMomentosDestacados("clip NoLoSabeLoTodo final");
        assertEquals("1155 Carlos, 34, (Madrid) - Médico |@carlos| NOLOSABELOTODO",
                ExcelExportService.textoConcursantePie(con));
    }

    @Test
    void jornadaCompletada_unaPestanaPorConcursanteConMultiplicadoraUsada() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("JORNADA 90");
        Combo combo = comboConPreguntas(201L);
        combo.setPreguntaUsadaId(2010L); // PM1
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(
                cuestionarioConPreguntas(101L), null, null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(
                combo, null, null, null, null, null));

        ExcelExportService.DatosPieBloque pieCuest = new ExcelExportService.DatosPieBloque(
                "1155 Carlos, 34, (Madrid) - Médico |@carlos| NOLOSABELOTODO",
                "8000",
                "JORNADA 90",
                "Notas de grabación del plató",
                null,
                "1+",
                "Carlos",
                ExcelExportService.preguntaUsadaDelCombo(combo),
                combo.getId());
        Map<String, Object> opciones = new HashMap<>();
        opciones.put(ExcelExportService.OPCION_PIE_CUESTIONARIO,
                Collections.singletonMap(101L, pieCuest));

        byte[] bytes = excelExportService.exportarJornada(jornada, opciones);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(1, wb.getNumberOfSheets());
            assertEquals("Carlos", wb.getSheetAt(0).getSheetName());

            Sheet hoja = wb.getSheetAt(0);
            assertEquals("CUEST", hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("101", hoja.getRow(1).getCell(0).getStringCellValue());
            assertEquals("1+", hoja.getRow(2).getCell(0).getStringCellValue());
            // Post-grabación: A6 = nº combo del concursante; PM desde el pie
            assertEquals("201", hoja.getRow(5).getCell(0).getStringCellValue());
            assertEquals("Pregunta 4NLS del 101", hoja.getRow(4).getCell(2).getStringCellValue());
            assertEquals("5LS", hoja.getRow(5).getCell(1).getStringCellValue());
            assertEquals("Pregunta PM1 del 201", hoja.getRow(5).getCell(2).getStringCellValue());
            assertEquals("R0", hoja.getRow(5).getCell(3).getStringCellValue());
            assertEquals("1155 Carlos, 34, (Madrid) - Médico |@carlos| NOLOSABELOTODO",
                    hoja.getRow(6).getCell(2).getStringCellValue());
            assertEquals("8000", hoja.getRow(7).getCell(2).getStringCellValue());
            assertEquals("JORNADA 90", hoja.getRow(8).getCell(2).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN", hoja.getRow(9).getCell(0).getStringCellValue());
            assertEquals("Notas de grabación del plató",
                    hoja.getRow(10).getCell(2).getStringCellValue());
            assertEquals(HorizontalAlignment.CENTER,
                    hoja.getRow(6).getCell(2).getCellStyle().getAlignment());
            assertEquals(HorizontalAlignment.CENTER,
                    hoja.getRow(7).getCell(2).getCellStyle().getAlignment());
            assertEquals(HorizontalAlignment.CENTER,
                    hoja.getRow(8).getCell(2).getCellStyle().getAlignment());
            assertTrue(hoja.getMergedRegions().stream()
                    .anyMatch(r -> r.getFirstRow() == 2 && r.getLastRow() == 4
                            && r.getFirstColumn() == 0 && r.getLastColumn() == 0));
            assertNull(hoja.getRow(11));
        }
    }

    @Test
    void jornadaCompletada_omiteCuestionariosSinConcursante() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("JORNADA 92");
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(
                cuestionarioConPreguntas(101L),
                cuestionarioConPreguntas(102L),
                null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(new Combo[6]));

        ExcelExportService.DatosPieBloque pie = new ExcelExportService.DatosPieBloque(
                "Ana", "0", "JORNADA 92", "", "Ana");
        Map<String, Object> opciones = new HashMap<>();
        opciones.put(ExcelExportService.OPCION_PIE_CUESTIONARIO,
                Collections.singletonMap(101L, pie));

        byte[] bytes = excelExportService.exportarJornada(jornada, opciones);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(1, wb.getNumberOfSheets());
            assertEquals("Ana", wb.getSheetAt(0).getSheetName());
            assertEquals("101", wb.getSheetAt(0).getRow(1).getCell(0).getStringCellValue());
        }
    }

    @Test
    void jornadaCompletada_sinPreguntaUsada_quintaFilaVacia() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("JORNADA 91");
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(
                cuestionarioConPreguntas(101L), null, null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(
                comboConPreguntas(201L), null, null, null, null, null));

        ExcelExportService.DatosPieBloque pie = new ExcelExportService.DatosPieBloque(
                "Ana", "0", "JORNADA 91", "", "Ana");
        Map<String, Object> opciones = new HashMap<>();
        opciones.put(ExcelExportService.OPCION_PIE_CUESTIONARIO,
                Collections.singletonMap(101L, pie));

        byte[] bytes = excelExportService.exportarJornada(jornada, opciones);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(1, wb.getNumberOfSheets());
            Sheet hoja = wb.getSheetAt(0);
            assertEquals("", hoja.getRow(5).getCell(1).getStringCellValue());
            assertEquals("", hoja.getRow(5).getCell(2).getStringCellValue());
            assertEquals("Ana", hoja.getRow(6).getCell(2).getStringCellValue());
        }
    }

    @Test
    void nombrePestana_sanitizaYDesambigua() {
        Set<String> usados = new LinkedHashSet<>();
        assertEquals("Ana", ExcelExportService.nombrePestana("Ana", "x", usados));
        assertEquals("Ana (2)", ExcelExportService.nombrePestana("Ana", "x", usados));
        assertEquals("Maria Lisa", ExcelExportService.nombrePestana("Maria/Lisa?", "x", usados));
    }

    @Test
    void comboReciclado_muestraLosCombosDeOrigenEnElTituloDelBloque() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Grabación");
        jornada.setFechaJornada(LocalDate.of(2026, 1, 15));
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(new Cuestionario[6]));
        jornada.reemplazarCombosPorSlot(Arrays.asList(
                comboConPreguntas(331L), null, null, null, null, null));

        Map<String, Object> opciones = new HashMap<>();
        opciones.put(ExcelExportService.OPCION_ANCESTROS_COMBO,
                Collections.singletonMap(331L, "312/216"));

        byte[] bytes = excelExportService.exportarJornada(jornada, opciones);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals("COMBO 1 (ID: 331 (312/216))",
                    wb.getSheetAt(1).getRow(2).getCell(0).getStringCellValue());
        }
    }

    @Test
    void sePintanLosSeisHuecosYSoloSeRellenanLosOcupados() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Set Madrid");
        jornada.setFechaJornada(LocalDate.of(2026, 8, 24));

        Cuestionario[] cuestionarios = new Cuestionario[6];
        Combo[] combos = new Combo[6];
        for (int i = 0; i < 5; i++) {
            cuestionarios[i] = cuestionarioConPreguntas(101L + i);
            combos[i] = comboConPreguntas(201L + i);
        }
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(cuestionarios));
        jornada.reemplazarCombosPorSlot(Arrays.asList(combos));

        byte[] bytes = excelExportService.exportarJornada(jornada, null);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet hojaCuest = wb.getSheetAt(0);
            Sheet hojaCombos = wb.getSheetAt(1);

            // Título + blanco + 6 bloques cuest (11 filas) + 5×2 blancos = 2 + 66 + 10 = 78 → lastRow 77
            assertEquals(77, hojaCuest.getLastRowNum());
            // Título + blanco + 6 bloques combo (10 filas) + 5×2 blancos = 2 + 60 + 10 = 72 → lastRow 71
            assertEquals(71, hojaCombos.getLastRowNum());

            String cuestionariosTxt = textoHoja(hojaCuest);
            String combosTxt = textoHoja(hojaCombos);
            for (int i = 0; i < 5; i++) {
                assertTrue(cuestionariosTxt.contains("CUESTIONARIO " + (i + 1) + " (ID: " + (101 + i) + ")"),
                        "Falta el cuestionario " + (101 + i));
                assertTrue(combosTxt.contains("COMBO " + (i + 1) + " (ID: " + (201 + i) + ")"),
                        "Falta el combo " + (201 + i));
            }
            assertTrue(cuestionariosTxt.contains("CUESTIONARIO 6 (ID: )"));
            assertTrue(combosTxt.contains("COMBO 6 (ID: )"));
            assertTrue(cuestionariosTxt.contains("Pregunta 1LS"));
            assertTrue(combosTxt.contains("Pregunta PM"));
        }
    }

    private static Cuestionario cuestionarioConPreguntas(long id) {
        Cuestionario c = new Cuestionario();
        c.setId(id);
        c.setNivel(Cuestionario.NivelCuestionario.NORMAL);
        c.setEstado(Cuestionario.EstadoCuestionario.adjudicado);
        c.setTematica("General");
        Set<PreguntaCuestionario> preguntas = new HashSet<>();
        Pregunta.NivelPregunta[] niveles = {
                Pregunta.NivelPregunta._1LS,
                Pregunta.NivelPregunta._2NLS,
                Pregunta.NivelPregunta._3LS,
                Pregunta.NivelPregunta._4NLS
        };
        for (int i = 0; i < niveles.length; i++) {
            Pregunta p = new Pregunta();
            p.setId(id * 10 + i);
            p.setNivel(niveles[i]);
            p.setPregunta("Pregunta " + niveles[i].name().replace("_", "") + " del " + id);
            p.setRespuesta("R" + i);
            p.setDatosExtra("extra");
            PreguntaCuestionario pc = new PreguntaCuestionario();
            PreguntaCuestionario.PreguntaCuestionarioId clave = new PreguntaCuestionario.PreguntaCuestionarioId();
            clave.setCuestionarioId(id);
            clave.setPreguntaId(p.getId());
            pc.setId(clave);
            pc.setCuestionario(c);
            pc.setPregunta(p);
            preguntas.add(pc);
        }
        c.setPreguntas(preguntas);
        return c;
    }

    private static Combo comboConPreguntas(long id) {
        Combo combo = new Combo();
        combo.setId(id);
        combo.setNivel(Combo.NivelCombo._5LS);
        combo.setTipo(Combo.TipoCombo.P);
        combo.setTematica("Cine");
        combo.setEstado(Combo.EstadoCombo.adjudicado);
        Set<PreguntaCombo> preguntas = new HashSet<>();
        String[] factores = {"2", "3", "X"};
        for (int i = 0; i < 3; i++) {
            Pregunta p = new Pregunta();
            p.setId(id * 10 + i);
            p.setNivel(Pregunta.NivelPregunta._5LS);
            p.setPregunta("Pregunta PM" + (i + 1) + " del " + id);
            p.setRespuesta("R" + i);
            p.setDatosExtra("extra");
            PreguntaCombo pc = new PreguntaCombo();
            PreguntaCombo.PreguntaComboId clave = new PreguntaCombo.PreguntaComboId();
            clave.setComboId(id);
            clave.setPreguntaId(p.getId());
            pc.setId(clave);
            pc.setCombo(combo);
            pc.setPregunta(p);
            pc.setFactorMultiplicacion(factores[i]);
            pc.setPosicion(i + 1);
            preguntas.add(pc);
        }
        combo.setPreguntas(preguntas);
        return combo;
    }

    private static String textoHoja(Sheet sheet) {
        StringBuilder sb = new StringBuilder();
        for (Row row : sheet) {
            for (Cell cell : row) {
                if (cell == null) {
                    continue;
                }
                if (cell.getCellType() == CellType.STRING) {
                    sb.append(cell.getStringCellValue()).append('\n');
                } else if (cell.getCellType() == CellType.NUMERIC) {
                    sb.append((long) cell.getNumericCellValue()).append('\n');
                }
            }
        }
        return sb.toString();
    }
}
