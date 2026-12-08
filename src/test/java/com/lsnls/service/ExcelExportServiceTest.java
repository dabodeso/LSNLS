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
import org.apache.poi.ss.usermodel.PrintSetup;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ExcelExportServiceTest {

    private final ExcelExportService excelExportService = new ExcelExportService();

    @Test
    void exportarJornadaVacia_generaPlantillaConSeisBloquesVacios() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Jornada test");
        jornada.setFechaJornada(LocalDate.of(2026, 8, 24));
        jornada.setCuestionarios(new HashSet<>());
        jornada.setCombos(new HashSet<>());

        byte[] bytes = excelExportService.exportarJornada(jornada);

        assertTrue(bytes.length > 0);
        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            assertEquals(2, wb.getNumberOfSheets());
            assertEquals("CUESTIONARIOS ADJUDICADOS", wb.getSheetAt(0).getSheetName());
            assertEquals("COMBOS ADJUDICADOS", wb.getSheetAt(1).getSheetName());

            Sheet hojaCuest = wb.getSheetAt(0);
            assertEquals("CUEST", hojaCuest.getRow(0).getCell(0).getStringCellValue());
            assertEquals("", valor(hojaCuest, 1, 0));
            assertEquals("CONCURSANTE", hojaCuest.getRow(6).getCell(0).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN", hojaCuest.getRow(9).getCell(0).getStringCellValue());
            assertEquals("NOTAS GUION", hojaCuest.getRow(10).getCell(0).getStringCellValue());
            assertEquals("CUEST", hojaCuest.getRow(55).getCell(0).getStringCellValue());
            assertEquals("", valor(hojaCuest, 56, 0));

            Sheet hojaCombos = wb.getSheetAt(1);
            assertEquals("COMBO", hojaCombos.getRow(0).getCell(0).getStringCellValue());
            assertEquals("", valor(hojaCombos, 1, 0));
            assertEquals("CONCURSANTE", hojaCombos.getRow(4).getCell(0).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN", hojaCombos.getRow(7).getCell(0).getStringCellValue());
            assertEquals("NOTAS GUION", hojaCombos.getRow(8).getCell(0).getStringCellValue());
            assertEquals("COMBO", hojaCombos.getRow(45).getCell(0).getStringCellValue());
            assertEquals("", valor(hojaCombos, 46, 0));

            assertEquals("CUESTIONARIOS - Jornada test", hojaCuest.getHeader().getCenter());
            assertEquals("COMBOS - Jornada test", hojaCombos.getHeader().getCenter());
            assertFalse(hojaCuest.getHeader().getCenter().contains("Jornada 2"));
            assertFalse(hojaCombos.getHeader().getCenter().contains("Jornada 2"));
            assertFalse(textoHoja(hojaCuest).contains("Jornada 2"));
            assertFalse(textoHoja(hojaCombos).contains("Jornada 2"));
        }
    }

    @Test
    void cabeceraImpresion_sustituyeJornadaMuestraDeLaPlantilla() {
        assertEquals("Cuestionarios - Jornada 322",
                ExcelExportService.sustituirJornadaMuestra("Cuestionarios - Jornada 2", "Jornada 322"));
        assertEquals("Combos - 450",
                ExcelExportService.sustituirJornadaMuestra("Combos - Jornada 2", "450"));
        assertEquals("Página &P de &N",
                ExcelExportService.sustituirJornadaMuestra("Página &P de &N", "322"));
        assertNull(ExcelExportService.sustituirJornadaMuestra(null, "322"));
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
            assertEquals("CUEST", hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("NIVEL", hoja.getRow(0).getCell(2).getStringCellValue());
            assertEquals("REC", hoja.getRow(0).getCell(6).getStringCellValue());
            assertEquals("101", hoja.getRow(1).getCell(0).getStringCellValue());

            // Cuatro preguntas; niveles como en plantilla (NLS→NOLS)
            assertEquals("1LS", hoja.getRow(1).getCell(2).getStringCellValue());
            assertEquals("2NOLS", hoja.getRow(2).getCell(2).getStringCellValue());
            assertEquals("3LS", hoja.getRow(3).getCell(2).getStringCellValue());
            assertEquals("4NOLS", hoja.getRow(4).getCell(2).getStringCellValue());
            assertEquals("Pregunta 1LS del 101", hoja.getRow(1).getCell(3).getStringCellValue());
            assertEquals("", valor(hoja, 5, 0));

            assertEquals("CONCURSANTE", hoja.getRow(6).getCell(0).getStringCellValue());
            assertEquals("RESULTADO", hoja.getRow(7).getCell(0).getStringCellValue());
            assertEquals("GRABACIÓN", hoja.getRow(8).getCell(0).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN", hoja.getRow(9).getCell(0).getStringCellValue());
            assertEquals("NOTAS GUION", hoja.getRow(10).getCell(0).getStringCellValue());
            assertEquals("", valor(hoja, 6, 3));
            assertEquals("", valor(hoja, 10, 3));

            // Plantilla: A:C etiqueta y D:G valor en filas de pie
            for (int filaPie = 6; filaPie <= 10; filaPie++) {
                final int fila = filaPie;
                assertTrue(hoja.getMergedRegions().stream()
                                .anyMatch(r -> r.getFirstRow() == fila && r.getLastRow() == fila
                                        && r.getFirstColumn() == 0 && r.getLastColumn() == 2),
                        "Falta merge A:C en fila de pie " + filaPie);
                assertTrue(hoja.getMergedRegions().stream()
                                .anyMatch(r -> r.getFirstRow() == fila && r.getLastRow() == fila
                                        && r.getFirstColumn() == 3 && r.getLastColumn() == 6),
                        "Falta merge D:G en fila de pie " + filaPie);
            }

            assertEquals(Math.round(6.85546875 * 256), hoja.getColumnWidth(0));
            assertEquals(Math.round(6.7109375 * 256), hoja.getColumnWidth(2));
            assertEquals(Math.round(50.5703125 * 256), hoja.getColumnWidth(3));
            assertEquals(Math.round(19.5703125 * 256), hoja.getColumnWidth(4));
            assertEquals(Math.round(44.28515625 * 256), hoja.getColumnWidth(5));
            assertEquals(Math.round(8.42578125 * 256), hoja.getColumnWidth(6));
            assertEquals(15.75f, hoja.getRow(0).getHeightInPoints(), 0.01f);
            assertEquals(39.95f, hoja.getRow(1).getHeightInPoints(), 0.01f);
            assertEquals(39.95f, hoja.getRow(4).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(6).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(9).getHeightInPoints(), 0.01f);
            assertEquals(164.40f, hoja.getRow(10).getHeightInPoints(), 0.01f);

            assertEquals("CUEST", hoja.getRow(11).getCell(0).getStringCellValue());
            assertEquals("", valor(hoja, 12, 0));
            assertEquals(164.40f, hoja.getRow(21).getHeightInPoints(), 0.01f);

            assertPrintSetupPlantilla(hoja);
            assertFuentesPlantillaCuestionarios(hoja);
        }
    }

    @Test
    void preCompletada_rellenaNotasDireccionDelCuestionarioYCombo() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Grabación");
        jornada.setFechaJornada(LocalDate.of(2026, 1, 15));

        Cuestionario cuestionario = cuestionarioConPreguntas(101L);
        cuestionario.setNotasDireccion("Nota dirección del cuest en jornada");
        Combo combo = comboConPreguntas(201L);
        combo.setNotasDireccion("Nota dirección del combo en jornada");

        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(
                cuestionario, null, null, null, null, null));
        jornada.reemplazarCombosPorSlot(Arrays.asList(
                combo, null, null, null, null, null));

        byte[] bytes = excelExportService.exportarJornada(jornada, null);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet hojaCuest = wb.getSheetAt(0);
            assertEquals("NOTAS DIRECCIÓN", hojaCuest.getRow(9).getCell(0).getStringCellValue());
            assertEquals("Nota dirección del cuest en jornada",
                    hojaCuest.getRow(9).getCell(3).getStringCellValue());
            assertEquals(HorizontalAlignment.LEFT,
                    hojaCuest.getRow(9).getCell(3).getCellStyle().getAlignment());
            assertEquals("NOTAS GUION", hojaCuest.getRow(10).getCell(0).getStringCellValue());
            assertEquals("", valor(hojaCuest, 10, 3));
            assertEquals("", valor(hojaCuest, 6, 3));
            assertEquals("", valor(hojaCuest, 8, 3));

            Sheet hojaCombos = wb.getSheetAt(1);
            assertEquals("NOTAS DIRECCIÓN", hojaCombos.getRow(7).getCell(0).getStringCellValue());
            assertEquals("Nota dirección del combo en jornada",
                    hojaCombos.getRow(7).getCell(5).getStringCellValue());
            assertEquals(HorizontalAlignment.LEFT,
                    hojaCombos.getRow(7).getCell(5).getCellStyle().getAlignment());
            assertEquals("NOTAS GUION", hojaCombos.getRow(8).getCell(0).getStringCellValue());
            assertEquals("", valor(hojaCombos, 8, 5));
            assertEquals("", valor(hojaCombos, 4, 5));
            assertEquals("", valor(hojaCombos, 6, 5));

            assertPrintSetupPlantilla(hojaCuest);
            assertPrintSetupPlantilla(hojaCombos);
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
            assertEquals("101", hojaCuest.getRow(1).getCell(0).getStringCellValue());
            // El id de combo no aparece en el bloque de cuestionarios pre-completada
            String texto = textoHoja(hojaCuest);
            assertTrue(texto.contains("101"));
            assertFalse(texto.contains("999"));
            assertEquals("999", wb.getSheetAt(1).getRow(1).getCell(0).getStringCellValue());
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
            assertEquals("COMBO", hoja.getRow(0).getCell(0).getStringCellValue());
            assertEquals("FAC", hoja.getRow(0).getCell(3).getStringCellValue());
            assertEquals("REC", hoja.getRow(0).getCell(8).getStringCellValue());
            assertEquals("201", hoja.getRow(1).getCell(0).getStringCellValue());

            assertEquals("P", hoja.getRow(1).getCell(2).getStringCellValue());
            assertEquals("X2", hoja.getRow(1).getCell(3).getStringCellValue());
            assertEquals("X3", hoja.getRow(2).getCell(3).getStringCellValue());
            assertEquals("5LS", hoja.getRow(1).getCell(4).getStringCellValue());
            assertEquals("Pregunta PM1 del 201", hoja.getRow(1).getCell(5).getStringCellValue());

            assertEquals("CONCURSANTE", hoja.getRow(4).getCell(0).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN", hoja.getRow(7).getCell(0).getStringCellValue());
            assertEquals("NOTAS GUION", hoja.getRow(8).getCell(0).getStringCellValue());

            for (int filaPie = 4; filaPie <= 8; filaPie++) {
                final int fila = filaPie;
                assertTrue(hoja.getMergedRegions().stream()
                                .anyMatch(r -> r.getFirstRow() == fila && r.getLastRow() == fila
                                        && r.getFirstColumn() == 0 && r.getLastColumn() == 4),
                        "Falta merge A:E en fila de pie " + filaPie);
                assertTrue(hoja.getMergedRegions().stream()
                                .anyMatch(r -> r.getFirstRow() == fila && r.getLastRow() == fila
                                        && r.getFirstColumn() == 5 && r.getLastColumn() == 8),
                        "Falta merge F:I en fila de pie " + filaPie);
            }

            assertEquals(Math.round(7.28515625 * 256), hoja.getColumnWidth(0));
            assertEquals(Math.round(4.42578125 * 256), hoja.getColumnWidth(2));
            assertEquals(Math.round(4.7109375 * 256), hoja.getColumnWidth(3));
            assertEquals(Math.round(6.7109375 * 256), hoja.getColumnWidth(4));
            assertEquals(Math.round(45 * 256), hoja.getColumnWidth(5));
            assertEquals(Math.round(17.140625 * 256), hoja.getColumnWidth(6));
            assertEquals(Math.round(43 * 256), hoja.getColumnWidth(7));
            assertEquals(Math.round(8.42578125 * 256), hoja.getColumnWidth(8));
            assertEquals(15.75f, hoja.getRow(0).getHeightInPoints(), 0.01f);
            assertEquals(50.1f, hoja.getRow(1).getHeightInPoints(), 0.01f);
            assertEquals(50.1f, hoja.getRow(3).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(4).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(7).getHeightInPoints(), 0.01f);
            assertEquals(202.8f, hoja.getRow(8).getHeightInPoints(), 0.01f);
            assertEquals(202.8f, hoja.getRow(17).getHeightInPoints(), 0.01f);

            assertPrintSetupPlantilla(hoja);
            assertFuentesPlantillaCombos(hoja);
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
                combo.getId(),
                new String[] {"200\nok", "R2", "R3", "R4", "R5"});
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
            assertEquals("200\nok", hoja.getRow(1).getCell(5).getStringCellValue());
            assertTrue(hoja.getRow(1).getCell(5).getCellStyle().getWrapText());
            assertEquals("R2", hoja.getRow(2).getCell(5).getStringCellValue());
            assertEquals("R3", hoja.getRow(3).getCell(5).getStringCellValue());
            assertEquals("R4", hoja.getRow(4).getCell(5).getStringCellValue());
            assertEquals("R5", hoja.getRow(5).getCell(5).getStringCellValue());
            assertEquals("1155 Carlos, 34, (Madrid) - Médico |@carlos| NOLOSABELOTODO",
                    hoja.getRow(6).getCell(2).getStringCellValue());
            assertEquals("8000", hoja.getRow(7).getCell(2).getStringCellValue());
            assertEquals("JORNADA 90", hoja.getRow(8).getCell(2).getStringCellValue());
            assertEquals("NOTAS DIRECCIÓN", hoja.getRow(9).getCell(0).getStringCellValue());
            assertEquals("Notas de grabación del plató",
                    hoja.getRow(10).getCell(2).getStringCellValue());
            assertEquals(33f, hoja.getRow(6).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(7).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(8).getHeightInPoints(), 0.01f);
            assertEquals(33f, hoja.getRow(9).getHeightInPoints(), 0.01f);
            assertEquals(216f, hoja.getRow(10).getHeightInPoints(), 0.01f);
            assertEquals(HorizontalAlignment.CENTER,
                    hoja.getRow(6).getCell(2).getCellStyle().getAlignment());
            assertEquals(HorizontalAlignment.CENTER,
                    hoja.getRow(7).getCell(2).getCellStyle().getAlignment());
            assertEquals(HorizontalAlignment.CENTER,
                    hoja.getRow(8).getCell(2).getCellStyle().getAlignment());
            assertEquals(HorizontalAlignment.LEFT,
                    hoja.getRow(9).getCell(2).getCellStyle().getAlignment());
            assertEquals(HorizontalAlignment.LEFT,
                    hoja.getRow(10).getCell(2).getCellStyle().getAlignment());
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
            assertEquals("331 (312/216)",
                    wb.getSheetAt(1).getRow(1).getCell(0).getStringCellValue());
        }
    }

    @Test
    void sePintanLosSeisBloquesYSoloSeRellenanLosOcupados() throws Exception {
        Jornada jornada = new Jornada();
        jornada.setNombre("Set Madrid");
        jornada.setFechaJornada(LocalDate.of(2026, 8, 24));

        Cuestionario[] cuestionarios = new Cuestionario[6];
        Combo[] combos = new Combo[6];
        for (int i = 0; i < 4; i++) {
            cuestionarios[i] = cuestionarioConPreguntas(101L + i);
            combos[i] = comboConPreguntas(201L + i);
        }
        jornada.reemplazarCuestionariosPorSlot(Arrays.asList(cuestionarios));
        jornada.reemplazarCombosPorSlot(Arrays.asList(combos));

        byte[] bytes = excelExportService.exportarJornada(jornada, null);

        try (Workbook wb = WorkbookFactory.create(new ByteArrayInputStream(bytes))) {
            Sheet hojaCuest = wb.getSheetAt(0);
            Sheet hojaCombos = wb.getSheetAt(1);

            assertEquals(65, hojaCuest.getLastRowNum());
            assertEquals(53, hojaCombos.getLastRowNum());

            for (int i = 0; i < 4; i++) {
                assertEquals(String.valueOf(101 + i),
                        hojaCuest.getRow(1 + i * 11).getCell(0).getStringCellValue());
                assertEquals(String.valueOf(201 + i),
                        hojaCombos.getRow(1 + i * 9).getCell(0).getStringCellValue());
            }
            assertEquals("", valor(hojaCuest, 45, 0));
            assertEquals("", valor(hojaCombos, 37, 0));
            assertEquals("CUEST", hojaCuest.getRow(55).getCell(0).getStringCellValue());
            assertEquals("COMBO", hojaCombos.getRow(45).getCell(0).getStringCellValue());
            assertTrue(textoHoja(hojaCuest).contains("Pregunta 1LS"));
            assertTrue(textoHoja(hojaCombos).contains("Pregunta PM"));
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

    /**
     * El export pre-completada debe conservar el page setup de la plantilla classpath
     * (sin recrearlo a mano).
     */
    private static void assertPrintSetupPlantilla(Sheet hoja) throws Exception {
        try (InputStream in = ExcelExportService.class.getResourceAsStream(ExcelExportService.PLANTILLA_RESOURCE)) {
            assertNotNull(in, "Falta la plantilla en el classpath");
            try (Workbook plantilla = WorkbookFactory.create(in)) {
                Sheet ref = plantilla.getSheet(hoja.getSheetName());
                assertNotNull(ref, "La plantilla no tiene hoja " + hoja.getSheetName());
                PrintSetup esperado = ref.getPrintSetup();
                PrintSetup actual = hoja.getPrintSetup();
                assertEquals(esperado.getLandscape(), actual.getLandscape());
                assertEquals(esperado.getPaperSize(), actual.getPaperSize());
                assertEquals(ref.getFitToPage(), hoja.getFitToPage());
                assertEquals(esperado.getFitWidth(), actual.getFitWidth());
                assertEquals(esperado.getFitHeight(), actual.getFitHeight());
                assertEquals(ref.getMargin(Sheet.TopMargin), hoja.getMargin(Sheet.TopMargin), 1e-9);
                assertEquals(ref.getMargin(Sheet.BottomMargin), hoja.getMargin(Sheet.BottomMargin), 1e-9);
                assertEquals(ref.getMargin(Sheet.LeftMargin), hoja.getMargin(Sheet.LeftMargin), 1e-9);
                assertEquals(ref.getMargin(Sheet.RightMargin), hoja.getMargin(Sheet.RightMargin), 1e-9);
                assertArrayEquals(ref.getRowBreaks(), hoja.getRowBreaks());
            }
        }
    }

    private static void assertFuentesPlantillaCuestionarios(Sheet hoja) {
        var wb = hoja.getWorkbook();
        var cabecera = wb.getFontAt(hoja.getRow(0).getCell(0).getCellStyle().getFontIndex());
        assertEquals("Calibri", cabecera.getFontName());
        assertTrue(cabecera.getBold());
        var id = wb.getFontAt(hoja.getRow(1).getCell(0).getCellStyle().getFontIndex());
        assertEquals("Calibri", id.getFontName());
        var pregunta = wb.getFontAt(hoja.getRow(1).getCell(3).getCellStyle().getFontIndex());
        assertEquals("Calibri", pregunta.getFontName());
        assertFalse(pregunta.getBold());
        var notasDireccion = wb.getFontAt(hoja.getRow(9).getCell(0).getCellStyle().getFontIndex());
        assertTrue(notasDireccion.getBold());
        var notasGuion = wb.getFontAt(hoja.getRow(10).getCell(0).getCellStyle().getFontIndex());
        assertTrue(notasGuion.getBold());
    }

    private static void assertFuentesPlantillaCombos(Sheet hoja) {
        var wb = hoja.getWorkbook();
        var cabecera = wb.getFontAt(hoja.getRow(0).getCell(0).getCellStyle().getFontIndex());
        assertEquals("Calibri", cabecera.getFontName());
        var pregunta = wb.getFontAt(hoja.getRow(1).getCell(5).getCellStyle().getFontIndex());
        assertEquals("Calibri", pregunta.getFontName());
        var notasDireccion = wb.getFontAt(hoja.getRow(7).getCell(0).getCellStyle().getFontIndex());
        assertTrue(notasDireccion.getBold());
        var notasGuion = wb.getFontAt(hoja.getRow(8).getCell(0).getCellStyle().getFontIndex());
        assertTrue(notasGuion.getBold());
    }

    private static String valor(Sheet hoja, int fila, int col) {
        Row row = hoja.getRow(fila);
        if (row == null) {
            return "";
        }
        Cell cell = row.getCell(col);
        if (cell == null) {
            return "";
        }
        if (cell.getCellType() == CellType.STRING) {
            return cell.getStringCellValue();
        }
        if (cell.getCellType() == CellType.NUMERIC) {
            return String.valueOf((long) cell.getNumericCellValue());
        }
        if (cell.getCellType() == CellType.BLANK) {
            return "";
        }
        return cell.toString();
    }
}
