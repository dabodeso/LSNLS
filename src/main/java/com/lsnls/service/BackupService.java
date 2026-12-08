package com.lsnls.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
public class BackupService {

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @Value("${spring.datasource.username}")
    private String databaseUsername;

    @Value("${spring.datasource.password}")
    private String databasePassword;

    @Value("${lsnls.backup.directory:./backup}")
    private String backupDirectory;

    @Value("${lsnls.backup.retention-days:7}")
    private int retentionDays;

    /**
     * Ruta (o nombre si esta en el PATH) del ejecutable mysqldump.
     * En Windows suele hacer falta la ruta absoluta, p.ej.
     * C:/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe
     */
    @Value("${lsnls.backup.mysqldump-path:mysqldump}")
    private String mysqldumpPath = "mysqldump";

    /** Ruta (o nombre si esta en el PATH) del cliente mysql, usado en la restauracion. */
    @Value("${lsnls.backup.mysql-path:mysql}")
    private String mysqlPath = "mysql";

    /** Los ficheros de 0 B mas recientes que esto se respetan (puede haber un dump en curso). */
    private static final long EMPTY_FILE_GRACE_MILLIS = 5 * 60 * 1000L;

    private static final DateTimeFormatter TIMESTAMP_FORMATTER = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    /**
     * Ejecuta backup automático todos los días a las 22:00 (10 PM) hora española
     */
    @Scheduled(cron = "0 0 22 * * ?", zone = "Europe/Madrid")
    public void executeScheduledBackup() {
        log.info("🔄 Iniciando backup automático programado");
        try {
            String backupFile = createBackup();
            log.info("✅ Backup automático completado: {}", backupFile);
        } catch (Exception e) {
            log.error("❌ Error en backup automático", e);
        } finally {
            // La limpieza debe correr aunque el backup falle (retención + ficheros vacíos)
            cleanupOldBackups();
        }
    }

    /**
     * Crea un backup manual de la base de datos.
     * Si mysqldump falla, termina con código != 0 o genera un fichero vacío, el .sql
     * parcial se elimina y se lanza IOException.
     */
    public String createBackup() throws IOException {
        log.info("📦 Iniciando creación de backup");

        // Crear directorio de backup si no existe
        Path backupPath = Paths.get(backupDirectory);
        if (!Files.exists(backupPath)) {
            Files.createDirectories(backupPath);
            log.info("📁 Directorio de backup creado: {}", backupPath);
        }

        // Generar nombre del archivo con timestamp
        String timestamp = LocalDateTime.now().format(TIMESTAMP_FORMATTER);
        String backupFileName = String.format("lsnls_backup_%s.sql", timestamp);
        Path backupFile = backupPath.resolve(backupFileName);

        // Extraer configuración de la base de datos
        DatabaseConfig dbConfig = extractDatabaseConfig();

        List<String> command = buildDumpCommand(dbConfig);

        log.info("🔧 Ejecutando comando: {} -h {} -P {} -u {} {}",
                command.get(0), dbConfig.host, dbConfig.port, dbConfig.username, dbConfig.database);

        boolean success = false;
        try {
            ProcessBuilder processBuilder = new ProcessBuilder(command);
            // La contraseña va por entorno: no aparece en la lista de procesos
            processBuilder.environment().put("MYSQL_PWD", dbConfig.password == null ? "" : dbConfig.password);
            processBuilder.redirectOutput(backupFile.toFile());
            processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);

            Process process = startProcess(processBuilder);
            int exitCode;
            try {
                exitCode = process.waitFor();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException("Backup interrumpido", e);
            }

            if (exitCode != 0) {
                throw new IOException("Error en mysqldump. Código de salida: " + exitCode);
            }

            long fileSize = Files.exists(backupFile) ? Files.size(backupFile) : 0L;
            if (fileSize == 0) {
                throw new IOException("mysqldump terminó sin error pero generó un backup vacío");
            }

            log.info("✅ Backup creado exitosamente: {} ({} bytes)", backupFileName, fileSize);
            success = true;
        } finally {
            if (!success) {
                deleteQuietly(backupFile);
            }
        }

        // Comprimir backup
        compressBackup(backupFile);

        return backupFileName;
    }

    /** Punto de extensión para poder simular el lanzamiento del proceso en tests. */
    Process startProcess(ProcessBuilder processBuilder) throws IOException {
        return processBuilder.start();
    }

    private List<String> buildDumpCommand(DatabaseConfig dbConfig) {
        return Arrays.asList(
            resolveExecutable(mysqldumpPath, "mysqldump"),
            "-h", dbConfig.host,
            "-P", dbConfig.port,
            "-u", dbConfig.username,
            "--single-transaction",
            "--routines",
            "--triggers",
            "--events",
            "--add-drop-database",
            "--create-options",
            "--complete-insert",
            "--extended-insert",
            "--set-charset",
            "--default-character-set=utf8mb4",
            dbConfig.database
        );
    }

    private static String resolveExecutable(String configured, String fallback) {
        return (configured == null || configured.isBlank()) ? fallback : configured.trim();
    }

    private void deleteQuietly(Path file) {
        try {
            if (Files.deleteIfExists(file)) {
                log.warn("🗑️ Eliminado backup incompleto/vacío: {}", file.getFileName());
            }
        } catch (IOException e) {
            log.warn("⚠️ No se pudo eliminar el backup incompleto: {}", file.getFileName(), e);
        }
    }

    /**
     * Comprime el archivo de backup usando PowerShell
     */
    private void compressBackup(Path backupFile) {
        try {
            String zipFile = backupFile.toString() + ".zip";
            List<String> command = Arrays.asList(
                "powershell",
                "-command",
                String.format("Compress-Archive -Path '%s' -DestinationPath '%s' -Force", 
                            backupFile.toString(), zipFile)
            );

            ProcessBuilder processBuilder = new ProcessBuilder(command);
            Process process = processBuilder.start();
            int exitCode = process.waitFor();

            if (exitCode == 0) {
                log.info("📦 Backup comprimido: {}", zipFile);
                // Eliminar archivo original
                Files.delete(backupFile);
            } else {
                log.warn("⚠️ No se pudo comprimir el backup: {}", backupFile);
            }
        } catch (Exception e) {
            log.warn("⚠️ Error al comprimir backup", e);
        }
    }

    /**
     * Limpia backups antiguos según la política de retención y elimina los
     * ficheros de backup de 0 B (restos de ejecuciones fallidas).
     */
    public void cleanupOldBackups() {
        log.info("🧹 Iniciando limpieza de backups antiguos (retención: {} días)", retentionDays);

        try {
            Path backupPath = Paths.get(backupDirectory);
            if (!Files.exists(backupPath)) {
                log.info("📁 Directorio de backup no existe, no hay nada que limpiar");
                return;
            }

            LocalDateTime cutoffDate = LocalDateTime.now().minusDays(retentionDays);
            long emptyCutoffMillis = System.currentTimeMillis() - EMPTY_FILE_GRACE_MILLIS;
            int deletedCount = 0;

            // Buscar archivos de backup
            List<Path> backupFiles;
            try (Stream<Path> stream = Files.list(backupPath)) {
                backupFiles = stream.filter(BackupService::isBackupFile).collect(Collectors.toList());
            }

            for (Path backupFile : backupFiles) {
                try {
                    boolean delete = false;
                    String reason = "antiguo";

                    if (Files.size(backupFile) == 0
                            && Files.getLastModifiedTime(backupFile).toMillis() < emptyCutoffMillis) {
                        delete = true;
                        reason = "vacío (0 B)";
                    } else {
                        LocalDateTime fileDate = extractDateFromFileName(backupFile.getFileName().toString());
                        delete = fileDate.isBefore(cutoffDate);
                    }

                    if (delete) {
                        Files.delete(backupFile);
                        deletedCount++;
                        log.info("🗑️ Eliminado backup {}: {}", reason, backupFile.getFileName());
                    }
                } catch (Exception e) {
                    log.warn("⚠️ Error al procesar archivo: {}", backupFile.getFileName(), e);
                }
            }

            log.info("✅ Limpieza completada. {} archivos eliminados", deletedCount);

        } catch (Exception e) {
            log.error("❌ Error durante la limpieza de backups", e);
        }
    }

    private static boolean isBackupFile(Path path) {
        String fileName = path.getFileName().toString();
        return fileName.startsWith("lsnls_backup_") &&
               (fileName.endsWith(".sql") || fileName.endsWith(".zip"));
    }

    /**
     * Lista los backups disponibles. Los ficheros de 0 B no se devuelven
     * (no son backups válidos y los eliminará la limpieza).
     */
    public List<BackupInfo> listBackups() {
        try {
            Path backupPath = Paths.get(backupDirectory);
            if (!Files.exists(backupPath)) {
                return List.of();
            }

            try (Stream<Path> stream = Files.list(backupPath)) {
                return stream
                    .filter(BackupService::isBackupFile)
                    .map(this::createBackupInfo)
                    .filter(info -> info.getSize() > 0)
                    .sorted(Comparator.comparing(BackupInfo::getCreatedAt).reversed())
                    .collect(Collectors.toList());
            }

        } catch (Exception e) {
            log.error("❌ Error al listar backups", e);
            return List.of();
        }
    }

    /**
     * Restaura la base de datos desde un backup
     */
    public boolean restoreBackup(String backupFileName) {
        log.info("🔄 Iniciando restauración desde: {}", backupFileName);

        try {
            Path backupPath = Paths.get(backupDirectory);
            Path backupFile = backupPath.resolve(backupFileName);

            if (!Files.exists(backupFile)) {
                log.error("❌ Archivo de backup no encontrado: {}", backupFile);
                return false;
            }

            if (Files.size(backupFile) == 0) {
                log.error("❌ El archivo de backup está vacío (0 B), no se restaura: {}", backupFile);
                return false;
            }

            // Crear backup de seguridad antes de restaurar
            String safetyBackup = createBackup();
            log.info("🛡️ Backup de seguridad creado: {}", safetyBackup);

            // Extraer configuración de la base de datos
            DatabaseConfig dbConfig = extractDatabaseConfig();

            // Comando mysql para restaurar
            List<String> command = new ArrayList<>(Arrays.asList(
                resolveExecutable(mysqlPath, "mysql"),
                "-h", dbConfig.host,
                "-P", dbConfig.port,
                "-u", dbConfig.username,
                dbConfig.database
            ));

            log.info("🔧 Ejecutando restauración...");

            ProcessBuilder processBuilder = new ProcessBuilder(command);
            processBuilder.environment().put("MYSQL_PWD", dbConfig.password == null ? "" : dbConfig.password);
            processBuilder.redirectInput(backupFile.toFile());
            processBuilder.redirectError(ProcessBuilder.Redirect.INHERIT);

            Process process = startProcess(processBuilder);
            int exitCode = process.waitFor();

            if (exitCode == 0) {
                log.info("✅ Restauración completada exitosamente");
                return true;
            } else {
                log.error("❌ Error en la restauración. Código de salida: {}", exitCode);
                return false;
            }

        } catch (Exception e) {
            log.error("❌ Error durante la restauración", e);
            return false;
        }
    }

    /**
     * Extrae la configuración de la base de datos desde la URL
     */
    private DatabaseConfig extractDatabaseConfig() {
        // Ejemplo: jdbc:mysql://localhost:3306/lsnls
        String url = databaseUrl.replace("jdbc:mysql://", "");
        String[] parts = url.split("/");
        
        String hostPort = parts[0];
        String database = parts[1].split("\\?")[0]; // Remover parámetros de conexión
        
        String[] hostPortParts = hostPort.split(":");
        String host = hostPortParts[0];
        String port = hostPortParts.length > 1 ? hostPortParts[1] : "3306";

        return new DatabaseConfig(host, port, database, databaseUsername, databasePassword);
    }

    /**
     * Extrae la fecha del nombre del archivo
     */
    private LocalDateTime extractDateFromFileName(String fileName) {
        try {
            // Formato: lsnls_backup_20241201_220000.sql
            String datePart = fileName.replace("lsnls_backup_", "").replace(".sql", "").replace(".zip", "");
            return LocalDateTime.parse(datePart, TIMESTAMP_FORMATTER);
        } catch (Exception e) {
            log.warn("⚠️ No se pudo extraer fecha del archivo: {}", fileName);
            return LocalDateTime.now().minusDays(30); // Archivo muy antiguo
        }
    }

    /**
     * Crea información del backup
     */
    private BackupInfo createBackupInfo(Path backupFile) {
        try {
            String fileName = backupFile.getFileName().toString();
            LocalDateTime createdAt = extractDateFromFileName(fileName);
            long size = Files.size(backupFile);
            boolean isCompressed = fileName.endsWith(".zip");

            return new BackupInfo(fileName, createdAt, size, isCompressed);
        } catch (Exception e) {
            log.warn("⚠️ Error al crear BackupInfo para: {}", backupFile.getFileName());
            return new BackupInfo(backupFile.getFileName().toString(), LocalDateTime.now(), 0, false);
        }
    }

    /**
     * Clase para configuración de base de datos
     */
    private static class DatabaseConfig {
        final String host;
        final String port;
        final String database;
        final String username;
        final String password;

        DatabaseConfig(String host, String port, String database, String username, String password) {
            this.host = host;
            this.port = port;
            this.database = database;
            this.username = username;
            this.password = password;
        }
    }

    /**
     * Clase para información del backup
     */
    public static class BackupInfo {
        private final String fileName;
        private final LocalDateTime createdAt;
        private final long size;
        private final boolean compressed;

        public BackupInfo(String fileName, LocalDateTime createdAt, long size, boolean compressed) {
            this.fileName = fileName;
            this.createdAt = createdAt;
            this.size = size;
            this.compressed = compressed;
        }

        public String getFileName() { return fileName; }
        public LocalDateTime getCreatedAt() { return createdAt; }
        public long getSize() { return size; }
        public boolean isCompressed() { return compressed; }
        /** Un backup de 0 B no es válido. */
        public boolean isValid() { return size > 0; }

        public String getFormattedSize() {
            if (size < 1024) return size + " B";
            if (size < 1024 * 1024) return String.format("%.1f KB", size / 1024.0);
            return String.format("%.1f MB", size / (1024.0 * 1024.0));
        }
    }
}
