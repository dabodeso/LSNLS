package com.lsnls.controller;

import com.lsnls.config.MensajesUsuario;
import com.lsnls.config.SlotsJornada;

import com.lsnls.dto.ApiResponse;
import com.lsnls.dto.JornadaDTO;
import com.lsnls.dto.ReciclajeComboDTO;
import com.lsnls.entity.AuditLog;
import com.lsnls.entity.Usuario;
import com.lsnls.service.AuthorizationService;
import com.lsnls.service.EditLockService;
import com.lsnls.service.JornadaService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/jornadas")
@CrossOrigin(origins = "*")
public class JornadaController {

    @Autowired
    private JornadaService jornadaService;

    @Autowired
    private AuthorizationService authService;

    @Autowired
    private EditLockService editLockService;

    @GetMapping
    @PreAuthorize("@authorizationService.canRead()")
    public ResponseEntity<ApiResponse<Page<JornadaDTO>>> obtenerTodas(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "id") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String fechaDesde,
            @RequestParam(required = false) String fechaHasta,
            @RequestParam(required = false) String buscar) {
        try {
            // Crear objeto de ordenamiento
            Sort sort = Sort.by(Sort.Direction.fromString(sortDir), sortBy);
            Pageable pageable = PageRequest.of(page, size, sort);
            
            Page<JornadaDTO> jornadas = jornadaService.obtenerTodasPaginadasConFiltros(
                pageable, estado, fechaDesde, fechaHasta, buscar);
            return ResponseEntity.ok(ApiResponse.exitoso("Jornadas obtenidas exitosamente", jornadas));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al obtener jornadas: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @GetMapping("/{id}")
    @PreAuthorize("@authorizationService.canRead()")
    public ResponseEntity<ApiResponse<JornadaDTO>> obtenerPorId(@PathVariable Long id) {
        try {
            Optional<JornadaDTO> jornada = jornadaService.obtenerPorId(id);
            if (jornada.isPresent()) {
                return ResponseEntity.ok(ApiResponse.exitoso("Jornada encontrada", jornada.get()));
            } else {
                return ResponseEntity.status(404)
                    .body(ApiResponse.error("Jornada con ID " + id + " no encontrada"));
            }
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error interno al obtener jornada: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<JornadaDTO>> crear(@RequestBody JornadaDTO jornadaDTO) {
        try {
            // Validaciones específicas de campos requeridos
            if (jornadaDTO.getNombre() == null || jornadaDTO.getNombre().trim().isEmpty()) {
                return ResponseEntity.badRequest()
                    .body(ApiResponse.error("El campo 'nombre' es obligatorio para crear una jornada"));
            }

            // Validar límites de cuestionarios y combos: la lista viene por huecos, los nulls no cuentan
            int cuestionariosElegidos = SlotsJornada.idsAsignados(jornadaDTO.getCuestionarioIds()).size();
            int combosElegidos = SlotsJornada.idsAsignados(jornadaDTO.getComboIds()).size();
            if (cuestionariosElegidos > SlotsJornada.TOTAL) {
                return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Una jornada puede tener máximo " + SlotsJornada.TOTAL + " cuestionarios. Has seleccionado " + cuestionariosElegidos + " cuestionarios. Deselecciona " + (cuestionariosElegidos - SlotsJornada.TOTAL) + " cuestionarios."));
            }
            if (combosElegidos > SlotsJornada.TOTAL) {
                return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Una jornada puede tener máximo " + SlotsJornada.TOTAL + " combos. Has seleccionado " + combosElegidos + " combos. Deselecciona " + (combosElegidos - SlotsJornada.TOTAL) + " combos."));
            }

            // Verificar autenticación
            Optional<Usuario> currentUserOpt = authService.getCurrentUser();
            if (currentUserOpt.isEmpty()) {
                return ResponseEntity.status(401)
                    .body(ApiResponse.error("Usuario no autenticado"));
            }
            
            Usuario currentUser = currentUserOpt.get();
            JornadaDTO nuevaJornada = jornadaService.crear(jornadaDTO, currentUser.getId());
            
            String mensaje = "Jornada '" + nuevaJornada.getNombre() + "' creada exitosamente";
            if (cuestionariosElegidos > 0) {
                mensaje += " con " + cuestionariosElegidos + " cuestionarios";
            }
            if (combosElegidos > 0) {
                mensaje += " y " + combosElegidos + " combos";
            }
            
            return ResponseEntity.ok(ApiResponse.exitoso(mensaje, nuevaJornada));
            
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error interno al crear jornada: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<JornadaDTO>> actualizar(@PathVariable Long id, @RequestBody JornadaDTO jornadaDTO) {
        try {
            editLockService.assertCanEdit(AuditLog.EntityType.JORNADA, id);
            JornadaDTO jornadaActualizada = jornadaService.actualizar(id, jornadaDTO);
            editLockService.logEntityUpdate(AuditLog.EntityType.JORNADA, id, "Actualización de jornada");
            return ResponseEntity.ok(ApiResponse.exitoso("Jornada actualizada exitosamente", jornadaActualizada));
        } catch (ObjectOptimisticLockingFailureException e) {
            return ResponseEntity.status(409)
                .body(ApiResponse.error("La jornada ha sido modificada por otro usuario. Por favor, recarga e intenta nuevamente."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al actualizar jornada: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("@authorizationService.canDelete()")
    public ResponseEntity<ApiResponse<Void>> eliminar(@PathVariable Long id) {
        try {
            jornadaService.eliminar(id);
            return ResponseEntity.ok(ApiResponse.exitoso("Jornada eliminada exitosamente", null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al eliminar jornada: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PutMapping("/{id}/estado")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<JornadaDTO>> cambiarEstado(@PathVariable Long id, @RequestBody Map<String, String> request) {
        try {
            String nuevoEstado = request.get("estado");
            if (nuevoEstado == null || nuevoEstado.trim().isEmpty()) {
                return ResponseEntity.badRequest()
                    .body(ApiResponse.error("El estado es requerido"));
            }
            
            editLockService.assertCanEdit(AuditLog.EntityType.JORNADA, id);
            JornadaDTO jornadaActualizada = jornadaService.cambiarEstado(id, nuevoEstado);
            editLockService.logEntityUpdate(AuditLog.EntityType.JORNADA, id, "Cambio de estado de jornada");
            return ResponseEntity.ok(ApiResponse.exitoso("Estado actualizado exitosamente", jornadaActualizada));
        } catch (ObjectOptimisticLockingFailureException e) {
            return ResponseEntity.status(409)
                .body(ApiResponse.error("La jornada ha sido modificada por otro usuario. Por favor, recarga e intenta nuevamente."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(409)
                .body(ApiResponse.error(MensajesUsuario.paraExcepcion(e)));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al cambiar estado: " + MensajesUsuario.paraExcepcion(e)));
        }
    }

    @GetMapping("/{id}/exportar-excel")
    @PreAuthorize("@authorizationService.canRead()")
    public ResponseEntity<?> exportarExcel(@PathVariable Long id) {
        try {
            byte[] excelData = jornadaService.exportarExcel(id);
            
            // Obtener información de la jornada para el nombre del archivo
            Optional<JornadaDTO> jornada = jornadaService.obtenerPorId(id);
            String nombreArchivo = "jornada_" + id;
            if (jornada.isPresent()) {
                nombreArchivo = "jornada_" + jornada.get().getNombre().replaceAll("[^a-zA-Z0-9]", "_");
                if (jornada.get().getFechaJornada() != null) {
                    nombreArchivo += "_" + jornada.get().getFechaJornada().toString();
                }
            }
            nombreArchivo += ".xlsx";
            
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_OCTET_STREAM);
            headers.setContentDispositionFormData("attachment", nombreArchivo);
            headers.setContentLength(excelData.length);
            
            return ResponseEntity.ok()
                .headers(headers)
                .body(excelData);
                
        } catch (IllegalArgumentException e) {
            String msg = e.getMessage() == null ? "" : e.getMessage();
            if (msg.contains("Lista")) {
                return ResponseEntity.status(409)
                    .body(ApiResponse.error(MensajesUsuario.sanitizar(msg)));
            }
            return ResponseEntity.notFound().build();
        } catch (Exception e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    @GetMapping("/{id}/contenido-otras")
    @PreAuthorize("@authorizationService.canRead()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> contenidoOtras(
            @PathVariable Long id,
            @RequestParam(defaultValue = "cuestionarios") String tipo) {
        try {
            List<Map<String, Object>> contenido = jornadaService.listarContenidoOtras(id, tipo);
            return ResponseEntity.ok(ApiResponse.exitoso("Contenido de otras jornadas", contenido));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al listar contenido de otras jornadas: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping("/{id}/arrastre/{tipo}/{itemId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> registrarArrastre(
            @PathVariable Long id,
            @PathVariable String tipo,
            @PathVariable Long itemId) {
        try {
            jornadaService.registrarArrastre(id, tipo, itemId);
            return ResponseEntity.ok(ApiResponse.exitoso("Arrastre anotado", null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404)
                .body(ApiResponse.error(MensajesUsuario.sanitizar(e.getMessage())));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error(MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al anotar el arrastre: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @DeleteMapping("/{id}/arrastre/{tipo}/{itemId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> quitarArrastre(
            @PathVariable Long id,
            @PathVariable String tipo,
            @PathVariable Long itemId) {
        try {
            jornadaService.quitarArrastre(id, tipo, itemId);
            return ResponseEntity.ok(ApiResponse.exitoso("Arrastre retirado", null));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404)
                .body(ApiResponse.error(MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al retirar el arrastre: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @GetMapping("/cuestionarios-disponibles")
    @PreAuthorize("@authorizationService.canRead()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> obtenerCuestionariosDisponibles() {
        try {
            List<Map<String, Object>> cuestionarios = jornadaService.obtenerCuestionariosDisponibles();
            return ResponseEntity.ok(ApiResponse.exitoso("Cuestionarios disponibles obtenidos", cuestionarios));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al obtener cuestionarios disponibles: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @GetMapping("/combos-disponibles")
    @PreAuthorize("@authorizationService.canRead()")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> obtenerCombosDisponibles() {
        try {
            List<Map<String, Object>> combos = jornadaService.obtenerCombosDisponibles();
            return ResponseEntity.ok(ApiResponse.exitoso("Combos disponibles obtenidos", combos));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al obtener combos disponibles: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping("/{jornadaId}/reutilizar-cuestionario/{cuestionarioId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> reutilizarCuestionario(
            @PathVariable Long jornadaId, 
            @PathVariable Long cuestionarioId) {
        try {
            // Verificar autenticación
            Optional<Usuario> currentUserOpt = authService.getCurrentUser();
            if (currentUserOpt.isEmpty()) {
                return ResponseEntity.status(401)
                    .body(ApiResponse.error("Usuario no autenticado"));
            }
            
            Usuario currentUser = currentUserOpt.get();
            jornadaService.reutilizarCuestionario(jornadaId, cuestionarioId, currentUser.getId());
            
            return ResponseEntity.ok(ApiResponse.exitoso(
                "Cuestionario " + cuestionarioId + " reutilizado correctamente. Ahora está disponible para usar en otras jornadas.", 
                "Cuestionario reutilizado"));
                
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al reutilizar cuestionario: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping("/{jornadaId}/quitar-reutilizacion-cuestionario/{cuestionarioId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> quitarReutilizacionCuestionario(
            @PathVariable Long jornadaId,
            @PathVariable Long cuestionarioId) {
        try {
            jornadaService.quitarReutilizacionCuestionario(jornadaId, cuestionarioId);
            return ResponseEntity.ok(ApiResponse.exitoso("Reutilización de cuestionario quitada", "OK"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("Error al quitar reutilización: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping("/{jornadaId}/reutilizar-combo/{comboId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> reutilizarCombo(
            @PathVariable Long jornadaId, 
            @PathVariable Long comboId) {
        try {
            // Verificar autenticación
            Optional<Usuario> currentUserOpt = authService.getCurrentUser();
            if (currentUserOpt.isEmpty()) {
                return ResponseEntity.status(401)
                    .body(ApiResponse.error("Usuario no autenticado"));
            }
            
            Usuario currentUser = currentUserOpt.get();
            jornadaService.reutilizarCombo(jornadaId, comboId, currentUser.getId());
            
            return ResponseEntity.ok(ApiResponse.exitoso(
                "Combo " + comboId + " reutilizado correctamente. Ahora está disponible para usar en otras jornadas.", 
                "Combo reutilizado"));
                
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al reutilizar combo: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping("/{jornadaId}/quitar-reutilizacion-combo/{comboId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> quitarReutilizacionCombo(
            @PathVariable Long jornadaId,
            @PathVariable Long comboId) {
        try {
            jornadaService.quitarReutilizacionCombo(jornadaId, comboId);
            return ResponseEntity.ok(ApiResponse.exitoso("Reutilización de combo quitada", "OK"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(ApiResponse.error("Error al quitar reutilización: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @PostMapping("/{jornadaId}/reciclar-combo-entero/{comboId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> reciclarComboEntero(
            @PathVariable Long jornadaId, 
            @PathVariable Long comboId) {
        try {
            // Verificar autenticación
            Optional<Usuario> currentUserOpt = authService.getCurrentUser();
            if (currentUserOpt.isEmpty()) {
                return ResponseEntity.status(401)
                    .body(ApiResponse.error("Usuario no autenticado"));
            }
            
            Usuario currentUser = currentUserOpt.get();
            jornadaService.reciclarComboEntero(jornadaId, comboId, currentUser.getId());
            
            return ResponseEntity.ok(ApiResponse.exitoso(
                "Combo " + comboId + " reciclado completamente. Queda aprobado y marcado como reutilizado.",
                "Combo reciclado"));
                
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (IllegalStateException e) {
            org.slf4j.LoggerFactory.getLogger(JornadaController.class)
                .warn("Reciclaje combo {} jornada {}: {}", comboId, jornadaId, e.getMessage());
            return ResponseEntity.status(409)
                .body(ApiResponse.error(MensajesUsuario.paraExcepcion(e)));
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(JornadaController.class)
                .error("Error al reciclar combo {} jornada {}: {}", comboId, jornadaId, e.getMessage(), e);
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al reciclar combo: " + MensajesUsuario.paraExcepcion(e)));
        }
    }

    @PostMapping("/{jornadaId}/reciclar-combo-parcial/{comboId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<ReciclajeComboDTO>> reciclarComboParcial(
            @PathVariable Long jornadaId, 
            @PathVariable Long comboId,
            @RequestBody Map<String, Object> request) {
        try {
            // Verificar autenticación
            Optional<Usuario> currentUserOpt = authService.getCurrentUser();
            if (currentUserOpt.isEmpty()) {
                return ResponseEntity.status(401)
                    .body(ApiResponse.error("Usuario no autenticado"));
            }
            
            // Obtener la pregunta usada del request
            Long preguntaUsadaId = null;
            if (request.containsKey("preguntaUsadaId")) {
                Object preguntaIdObj = request.get("preguntaUsadaId");
                if (preguntaIdObj instanceof Number) {
                    preguntaUsadaId = ((Number) preguntaIdObj).longValue();
                } else if (preguntaIdObj instanceof String) {
                    preguntaUsadaId = Long.valueOf((String) preguntaIdObj);
                }
            }
            
            if (preguntaUsadaId == null) {
                return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Se debe especificar la pregunta usada"));
            }
            
            Usuario currentUser = currentUserOpt.get();
            ReciclajeComboDTO reciclaje = jornadaService.reciclarComboParcial(
                jornadaId, comboId, preguntaUsadaId, currentUser.getId());
            
            return ResponseEntity.ok(ApiResponse.exitoso(
                "Combo reciclado parcialmente. Se creó un nuevo combo con las preguntas restantes.", 
                reciclaje));
                
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                .body(ApiResponse.error("Error de validación: " + MensajesUsuario.sanitizar(e.getMessage())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al reciclar combo parcialmente: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }

    @DeleteMapping("/{jornadaId}/reciclaje-combo/{comboHijoId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<ApiResponse<String>> cancelarReciclajeCombo(
            @PathVariable Long jornadaId,
            @PathVariable Long comboHijoId) {
        try {
            jornadaService.cancelarReciclajeCombo(jornadaId, comboHijoId);
            return ResponseEntity.ok(ApiResponse.exitoso("Reciclaje cancelado", "OK"));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                .body(ApiResponse.error("Error al cancelar el reciclaje: " + MensajesUsuario.sanitizar(e.getMessage())));
        }
    }
} 