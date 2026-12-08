package com.lsnls.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

class BackupServiceCreateTest {

    @TempDir
    Path tempDir;

    private BackupService service;

    @BeforeEach
    void setUp() {
        service = spy(new BackupService());
        ReflectionTestUtils.setField(service, "databaseUrl", "jdbc:mysql://localhost:3306/lsnls?useSSL=false");
        ReflectionTestUtils.setField(service, "databaseUsername", "root");
        ReflectionTestUtils.setField(service, "databasePassword", "secreto");
        ReflectionTestUtils.setField(service, "backupDirectory", tempDir.toString());
        ReflectionTestUtils.setField(service, "retentionDays", 7);
    }

    private long contarFicherosBackup() throws IOException {
        try (Stream<Path> s = Files.list(tempDir)) {
            return s.filter(p -> p.getFileName().toString().startsWith("lsnls_backup_")).count();
        }
    }

    @Test
    void createBackup_binarioInexistente_noDejaSqlVacio() throws Exception {
        ReflectionTestUtils.setField(service, "mysqldumpPath", tempDir.resolve("no-existe-mysqldump").toString());

        assertThrows(IOException.class, () -> service.createBackup());

        assertEquals(0, contarFicherosBackup());
    }

    @Test
    void createBackup_exitCodeDistintoDeCero_borraSqlVacio() throws Exception {
        Process process = mock(Process.class);
        when(process.waitFor()).thenReturn(2);
        doReturn(process).when(service).startProcess(any());

        IOException ex = assertThrows(IOException.class, () -> service.createBackup());

        assertTrue(ex.getMessage().contains("2"));
        assertEquals(0, contarFicherosBackup());
    }

    @Test
    void createBackup_exitCeroPeroFicheroVacio_borraYFalla() throws Exception {
        Process process = mock(Process.class);
        when(process.waitFor()).thenReturn(0);
        doAnswer(inv -> {
            ProcessBuilder pb = inv.getArgument(0);
            Files.createFile(pb.redirectOutput().file().toPath());
            return process;
        }).when(service).startProcess(any());

        assertThrows(IOException.class, () -> service.createBackup());

        assertEquals(0, contarFicherosBackup());
    }

    @Test
    void createBackup_usaRutaConfigurada_yPasswordPorEntorno() throws Exception {
        ReflectionTestUtils.setField(service, "mysqldumpPath", "C:/mysql/bin/mysqldump.exe");
        Process process = mock(Process.class);
        when(process.waitFor()).thenReturn(1);
        doReturn(process).when(service).startProcess(any());

        assertThrows(IOException.class, () -> service.createBackup());

        ArgumentCaptor<ProcessBuilder> captor = ArgumentCaptor.forClass(ProcessBuilder.class);
        org.mockito.Mockito.verify(service).startProcess(captor.capture());
        ProcessBuilder pb = captor.getValue();
        assertEquals("C:/mysql/bin/mysqldump.exe", pb.command().get(0));
        assertEquals("secreto", pb.environment().get("MYSQL_PWD"));
        assertTrue(pb.command().stream().noneMatch(a -> a.startsWith("-p")));
        assertFalse(pb.command().contains("secreto"));
    }

    @Test
    void createBackup_rutaVacia_usaMysqldumpPorDefecto() throws Exception {
        ReflectionTestUtils.setField(service, "mysqldumpPath", "  ");
        Process process = mock(Process.class);
        when(process.waitFor()).thenReturn(1);
        doReturn(process).when(service).startProcess(any());

        assertThrows(IOException.class, () -> service.createBackup());

        ArgumentCaptor<ProcessBuilder> captor = ArgumentCaptor.forClass(ProcessBuilder.class);
        org.mockito.Mockito.verify(service).startProcess(captor.capture());
        assertEquals("mysqldump", captor.getValue().command().get(0));
    }

    @Test
    void cleanupOldBackups_borraVaciosAntiguosPeroRespetaRecientes() throws Exception {
        String nombreReciente = "lsnls_backup_20991231_220000.sql";
        Path vacioViejo = tempDir.resolve("lsnls_backup_20991230_220000.sql");
        Path vacioReciente = tempDir.resolve(nombreReciente);
        Path valido = tempDir.resolve("lsnls_backup_20991229_220000.sql");
        Files.createFile(vacioViejo);
        Files.setLastModifiedTime(vacioViejo, FileTime.fromMillis(System.currentTimeMillis() - 3_600_000L));
        Files.createFile(vacioReciente);
        Files.writeString(valido, "-- dump");

        service.cleanupOldBackups();

        assertFalse(Files.exists(vacioViejo));
        assertTrue(Files.exists(vacioReciente));
        assertTrue(Files.exists(valido));
    }

    @Test
    void listBackups_excluyeFicherosDeCeroBytes() throws Exception {
        Files.createFile(tempDir.resolve("lsnls_backup_20991230_220000.sql"));
        Files.writeString(tempDir.resolve("lsnls_backup_20991229_220000.sql"), "-- dump");

        List<BackupService.BackupInfo> backups = service.listBackups();

        assertEquals(1, backups.size());
        assertEquals("lsnls_backup_20991229_220000.sql", backups.get(0).getFileName());
        assertTrue(backups.get(0).isValid());
    }

    @Test
    void executeScheduledBackup_aunqueFalle_ejecutaLimpieza() throws Exception {
        Process process = mock(Process.class);
        when(process.waitFor()).thenReturn(1);
        doReturn(process).when(service).startProcess(any());
        Path vacioViejo = tempDir.resolve("lsnls_backup_20200101_220000.sql");
        Files.createFile(vacioViejo);

        service.executeScheduledBackup();

        assertFalse(Files.exists(vacioViejo));
    }
}
