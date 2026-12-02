package com.lsnls.controller;

import com.lsnls.config.MensajesUsuario;

import com.lsnls.dto.ConcursanteDTO;
import com.lsnls.entity.AuditLog;
import com.lsnls.service.ConcursanteService;
import com.lsnls.service.EditLockService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;
import java.util.HashMap;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

@RestController
@RequestMapping("/api/concursantes")
@PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_CONSULTA', 'ROLE_GUION', 'ROLE_VERIFICACION', 'ROLE_DIRECCION')")
public class ConcursanteController {

    @Autowired
    private ConcursanteService concursanteService;

    @Autowired
    private EditLockService editLockService;

    @GetMapping
    public ResponseEntity<?> findAll(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size,
            @RequestParam(defaultValue = "numeroConcursante") String sortBy,
            @RequestParam(defaultValue = "asc") String sortDir,
            @RequestParam(required = false) String numeroConcursante,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) String jornada,
            @RequestParam(required = false) String lugar,
            @RequestParam(required = false) String numeroPrograma,
            @RequestParam(required = false) String duracionFinalMin,
            @RequestParam(required = false) String duracionFinalMax,
            @RequestParam(required = false) String valoracionFinal,
            @RequestParam(required = false) String bonico,
            @RequestParam(required = false) String busqueda) {
        try {
            // Para numeroConcursante (y en general) los NULLs van siempre al final
            boolean asc = !sortDir.equalsIgnoreCase("desc");
            Sort.Order order = asc
                ? Sort.Order.asc(sortBy).nullsLast()
                : Sort.Order.desc(sortBy).nullsLast();
            Pageable pageable = PageRequest.of(page, size, Sort.by(order));
            
            Page<ConcursanteDTO> concursantes = concursanteService.findAllPaginatedWithFilters(
                pageable, numeroConcursante, estado, jornada, lugar, numeroPrograma, duracionFinalMin, duracionFinalMax, valoracionFinal, bonico, busqueda);
            return ResponseEntity.ok(concursantes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error interno al obtener concursantes: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }
    
    @GetMapping("/all")
    public ResponseEntity<?> findAllWithoutPagination() {
        try {
            List<ConcursanteDTO> concursantes = concursanteService.findAll();
            return ResponseEntity.ok(concursantes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error interno al obtener concursantes: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    public ResponseEntity<?> findById(@PathVariable Long id) {
        try {
            ConcursanteDTO concursante = concursanteService.findById(id);
            if (concursante == null) {
                return ResponseEntity.status(404).body("Concursante con ID " + id + " no encontrado");
            }
            return ResponseEntity.ok(concursante);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al buscar concursante: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @GetMapping("/estado/{estado}")
    public ResponseEntity<?> findByEstado(@PathVariable String estado) {
        try {
            if (estado == null || estado.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("El estado es requerido");
            }
            List<ConcursanteDTO> concursantes = concursanteService.findByEstado(estado);
            return ResponseEntity.ok(concursantes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error interno al buscar concursantes por estado: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @GetMapping("/programa/{programaId}")
    public ResponseEntity<?> findByProgramaId(@PathVariable Long programaId) {
        try {
            if (programaId == null) {
                return ResponseEntity.badRequest().body("El ID del programa es requerido");
            }
            List<ConcursanteDTO> concursantes = concursanteService.findByProgramaId(programaId);
            return ResponseEntity.ok(concursantes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error interno al buscar concursantes por programa: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @GetMapping("/disponibles")
    public ResponseEntity<?> findConcursantesDisponibles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String busqueda,
            @RequestParam(required = false) String estado,
            @RequestParam(required = false) Integer programaId) {
        try {
            Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
            Page<ConcursanteDTO> concursantes = concursanteService.findConcursantesSinProgramaPaginated(pageable, busqueda, estado, programaId);
            return ResponseEntity.ok(concursantes);
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body("Error interno al obtener concursantes disponibles: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PostMapping
    @PreAuthorize("@authorizationService.canCreateConcursante()")
    public ResponseEntity<?> create(@RequestBody ConcursanteDTO concursanteDTO) {
        try {
            // Validaciones específicas de campos requeridos
            if (concursanteDTO.getNombre() == null || concursanteDTO.getNombre().trim().isEmpty()) {
                return ResponseEntity.badRequest().body("El campo 'nombre' es obligatorio para crear un concursante");
            }

            // Validar duración si se proporciona
            if (concursanteDTO.getDuracion() != null && !concursanteDTO.getDuracion().trim().isEmpty()) {
                if (!concursanteDTO.getDuracion().matches("^\\d{1,2}:\\d{2}$")) {
                    return ResponseEntity.badRequest().body("La duración debe tener formato MM:SS (ejemplo: 25:30)");
                }
            }

            ConcursanteDTO nuevoConcursante = concursanteService.create(concursanteDTO);
            return ResponseEntity.ok(nuevoConcursante);
        } catch (RuntimeException e) {
            String mensaje = e.getMessage();
            if (mensaje.contains("cuestionario") && mensaje.contains("estado")) {
                return ResponseEntity.badRequest().body("Error de asignación: " + mensaje);
            }
            if (mensaje.contains("combo") && mensaje.contains("estado")) {
                return ResponseEntity.badRequest().body("Error de asignación: " + mensaje);
            }
            return ResponseEntity.badRequest().body("Error al crear concursante: " + mensaje);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al crear concursante: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<?> update(@PathVariable Long id, @RequestBody ConcursanteDTO concursanteDTO) {
        try {
            ConcursanteDTO concursanteActualizado = concursanteService.update(id, concursanteDTO);
            return ResponseEntity.ok(concursanteActualizado);
        } catch (ObjectOptimisticLockingFailureException e) {
            return ResponseEntity.status(409).body("El concursante ha sido modificado por otro usuario. Por favor, recarga e intenta nuevamente.");
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error al actualizar concursante: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PatchMapping("/{id}/campo")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<?> updateCampo(@PathVariable Long id, @RequestBody Map<String, Object> campo) {
        try {
            editLockService.assertCanEdit(AuditLog.EntityType.CONCURSANTE, id);
            return ResponseEntity.ok(concursanteService.updateCampo(id, campo));
        } catch (ResponseStatusException e) {
            return ResponseEntity.status(e.getStatus()).body(e.getReason());
        } catch (ObjectOptimisticLockingFailureException e) {
            return ResponseEntity.status(409).body("El concursante ha sido modificado por otro usuario. Por favor, recarga e intenta nuevamente.");
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error al actualizar campo: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PostMapping("/{concursanteId}/asignar-programa/{programaId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<?> asignarAPrograma(
            @PathVariable Long concursanteId,
            @PathVariable Long programaId,
            @RequestParam(required = false) Integer posicion) {
        try {
            ConcursanteDTO concursante = concursanteService.asignarAPrograma(concursanteId, programaId, posicion);
            return ResponseEntity.ok(concursante);
        } catch (RuntimeException e) {
            String mensaje = e.getMessage();
            if (mensaje.contains("no encontrado")) {
                return ResponseEntity.status(404).body(mensaje);
            }
            return ResponseEntity.badRequest().body("Error al asignar concursante a programa: " + mensaje);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al asignar concursante a programa: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @DeleteMapping("/{concursanteId}/desasignar-programa")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<?> desasignarDePrograma(
            @PathVariable Long concursanteId,
            @RequestParam(required = false) Long programaId) {
        try {
            ConcursanteDTO concursante = concursanteService.desasignarDePrograma(concursanteId, programaId);
            return ResponseEntity.ok(concursante);
        } catch (RuntimeException e) {
            String mensaje = e.getMessage();
            if (mensaje.contains("no encontrado")) {
                return ResponseEntity.status(404).body(mensaje);
            }
            return ResponseEntity.badRequest().body("Error al desasignar concursante del programa: " + mensaje);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al desasignar concursante del programa: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PutMapping("/{concursanteId}/programa/{programaId}/posicion")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<?> moverPosicionEnPrograma(
            @PathVariable Long concursanteId,
            @PathVariable Long programaId,
            @RequestBody Map<String, Object> request) {
        try {
            Object dirObj = request != null ? request.get("direccion") : null;
            if (dirObj == null) {
                return ResponseEntity.badRequest().body("Error: Falta el parámetro direccion (up o down)");
            }
            ConcursanteDTO concursante = concursanteService.moverPosicionEnPrograma(
                    concursanteId, programaId, dirObj.toString());
            return ResponseEntity.ok(concursante);
        } catch (org.springframework.security.access.AccessDeniedException e) {
            return ResponseEntity.status(403).body(e.getMessage());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(MensajesUsuario.sanitizar(e.getMessage()));
        } catch (RuntimeException e) {
            String mensaje = e.getMessage() == null ? "" : e.getMessage();
            if (mensaje.contains("no encontrado")) {
                return ResponseEntity.status(404).body(mensaje);
            }
            return ResponseEntity.badRequest().body("Error al mover concursante: " + MensajesUsuario.sanitizar(mensaje));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    "Error interno al mover concursante: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PostMapping("/{concursanteId}/asignar-jornada/{jornadaId}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<?> asignarAJornada(@PathVariable Long concursanteId, @PathVariable Long jornadaId) {
        try {
            ConcursanteDTO concursante = concursanteService.asignarAJornada(concursanteId, jornadaId);
            return ResponseEntity.ok(concursante);
        } catch (RuntimeException e) {
            String mensaje = e.getMessage();
            if (mensaje.contains("no encontrado")) {
                return ResponseEntity.status(404).body(mensaje);
            }
            return ResponseEntity.badRequest().body("Error al asignar concursante a jornada: " + mensaje);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al asignar concursante a jornada: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @DeleteMapping("/{concursanteId}/desasignar-jornada")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<?> desasignarDeJornada(@PathVariable Long concursanteId) {
        try {
            ConcursanteDTO concursante = concursanteService.desasignarDeJornada(concursanteId);
            return ResponseEntity.ok(concursante);
        } catch (RuntimeException e) {
            String mensaje = e.getMessage();
            if (mensaje.contains("no encontrado")) {
                return ResponseEntity.status(404).body(mensaje);
            }
            return ResponseEntity.badRequest().body("Error al desasignar concursante de la jornada: " + mensaje);
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al desasignar concursante de la jornada: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }

    @PostMapping("/{id}/foto")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_GUION', 'ROLE_DIRECCION')")
    public ResponseEntity<?> subirFoto(@PathVariable Long id, @RequestParam("foto") MultipartFile foto) {
        try {
            String urlFoto = concursanteService.subirFoto(id, foto);
            Map<String, String> response = new HashMap<>();
            response.put("url", urlFoto);
            response.put("foto", urlFoto);
            response.put("mensaje", "Foto subida correctamente");
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            Map<String, String> error = new HashMap<>();
            error.put("error", "Error al subir la foto: " + MensajesUsuario.sanitizar(e.getMessage()));
            return ResponseEntity.badRequest().body(error);
        }
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyAuthority('ROLE_ADMIN', 'ROLE_DIRECCION')")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        try {
            // Verificar que el concursante existe
            ConcursanteDTO concursanteExistente = concursanteService.findById(id);
            if (concursanteExistente == null) {
                return ResponseEntity.status(404).body("Concursante con ID " + id + " no encontrado");
            }

            concursanteService.delete(id);
            return ResponseEntity.ok().body("Concursante eliminado exitosamente");
        } catch (IllegalArgumentException e) {
            // Mensajes específicos de validación
            return ResponseEntity.badRequest().body(MensajesUsuario.sanitizar(e.getMessage()));
        } catch (org.springframework.dao.DataIntegrityViolationException e) {
            return ResponseEntity.badRequest().body("No se puede eliminar el concursante porque tiene datos asociados. Revisa sus asignaciones primero.");
        } catch (Exception e) {
            return ResponseEntity.badRequest().body("Error interno al eliminar concursante: " + MensajesUsuario.sanitizar(e.getMessage()));
        }
    }
} 