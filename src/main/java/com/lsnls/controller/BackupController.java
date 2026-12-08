package com.lsnls.controller;

import com.lsnls.config.MensajesUsuario;

import com.lsnls.service.BackupService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Slf4j
@RestController
@RequestMapping("/api/backup")
@CrossOrigin(origins = "*")
public class BackupController {

    @Autowired
    private BackupService backupService;

    /**
     * Lista todos los backups disponibles
     */
    @GetMapping
    @PreAuthorize("@authorizationService.canAdministrar()")
    public ResponseEntity<?> listBackups() {
        try {
            List<BackupService.BackupInfo> backups = backupService.listBackups();
            return ResponseEntity.ok(backups);
        } catch (Exception e) {
            log.error("Error al listar backups", e);
            return ResponseEntity.internalServerError().body("Error interno al listar backups: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    /**
     * Crea un backup manual
     */
    @PostMapping("/create")
    @PreAuthorize("@authorizationService.canAdministrar()")
    public ResponseEntity<Map<String, Object>> createBackup() {
        try {
            String backupFile = backupService.createBackup();
            
            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Backup creado exitosamente",
                "fileName", backupFile
            ));
        } catch (Exception e) {
            log.error("Error al crear backup", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error al crear backup: " + MensajesUsuario.sanitizar(e.getMessage())
            ));
        } finally {
            // Limpieza (retención + ficheros de 0 B) aunque el backup falle
            try {
                backupService.cleanupOldBackups();
            } catch (Exception e) {
                log.warn("Error en limpieza tras crear backup", e);
            }
        }
    }

    /**
     * Restaura la base de datos desde un backup
     */
    @PostMapping("/restore/{fileName}")
    @PreAuthorize("@authorizationService.canAdministrar()")
    public ResponseEntity<Map<String, Object>> restoreBackup(@PathVariable String fileName) {
        try {
            boolean success = backupService.restoreBackup(fileName);
            
            if (success) {
                return ResponseEntity.ok(Map.of(
                    "success", true,
                    "message", "Base de datos restaurada exitosamente",
                    "fileName", fileName
                ));
            } else {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "message", "Error al restaurar la base de datos"
                ));
            }
        } catch (Exception e) {
            log.error("Error al restaurar backup", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error al restaurar backup: " + MensajesUsuario.sanitizar(e.getMessage())
            ));
        }
    }

    /**
     * Ejecuta limpieza de backups antiguos
     */
    @PostMapping("/cleanup")
    @PreAuthorize("@authorizationService.canAdministrar()")
    public ResponseEntity<Map<String, Object>> cleanupBackups() {
        try {
            backupService.cleanupOldBackups();
            
            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Limpieza de backups completada"
            ));
        } catch (Exception e) {
            log.error("Error al limpiar backups", e);
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "message", "Error al limpiar backups: " + MensajesUsuario.sanitizar(e.getMessage())
            ));
        }
    }

    /**
     * Obtiene información del estado del sistema de backup
     */
    @GetMapping("/status")
    @PreAuthorize("@authorizationService.canAdministrar()")
    public ResponseEntity<?> getBackupStatus() {
        try {
            List<BackupService.BackupInfo> backups = backupService.listBackups();
            
            long totalSize = backups.stream()
                .mapToLong(BackupService.BackupInfo::getSize)
                .sum();
            
            // listBackups() ya excluye los ficheros de 0 B (no son backups válidos)
            Map<String, Object> status = new LinkedHashMap<>();
            status.put("totalBackups", backups.size());
            status.put("totalSize", totalSize);
            status.put("formattedTotalSize", formatSize(totalSize));
            status.put("latestBackup", backups.isEmpty() ? null : backups.get(0));
            status.put("backups", backups);
            return ResponseEntity.ok(status);
        } catch (Exception e) {
            log.error("Error al obtener estado de backup", e);
            return ResponseEntity.internalServerError().body("Error interno al obtener estado de backup: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    /**
     * Formatea el tamaño en bytes a formato legible
     */
    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format("%.1f KB", bytes / 1024.0);
        if (bytes < 1024 * 1024 * 1024) return String.format("%.1f MB", bytes / (1024.0 * 1024.0));
        return String.format("%.1f GB", bytes / (1024.0 * 1024.0 * 1024.0));
    }
} 