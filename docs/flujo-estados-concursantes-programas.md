# Flujo de estados: concursantes y programas

Documento del comportamiento **real** del código en `lsnls/` (servicios, controladores, schema y JS estático). No describe reglas de negocio aspiracionales: solo lo que el código ejecuta hoy.

> **Nota:** `TransicionesEstado` (`src/main/java/com/lsnls/config/TransicionesEstado.java`) valida el grafo de **combo/cuestionario**, no el de concursantes ni programas.

---

## 1. Concursantes

### 1.1 Estados posibles

| Fuente | Valores |
| --- | --- |
| Enum `EstadoConcursante` | `GRABADO`, `EDITADO`, `PROGRAMADO`, `EMITIDO`, `ARCHIVADO` |
| Entidad `Concursante.estado` | `String` (no usa el enum JPA) |
| Schema SQL | `concursantes.estado VARCHAR(255)` (sin ENUM) |
| Normalización servidor | `null` / vacío / `"borrador"` → `"grabado"`; resto en minúsculas |
| Formulario UI (`concursantes.html`) | `grabado`, `editado`, `programado`, `emitido`, `archivado` |
| Select inline tabla | Si no está en programa: desde `grabado`/`archivado` → `{grabado, editado, archivado}`; desde otros → `{grabado, editado}`. Si está asignado a programa: solo el estado actual (bloqueado) |
| Filtro listado | `grabado`, `editado`, `programado`, `emitido` (sin `archivado`) |
| Guión (UI) | Solo puede elegir `grabado` al crear/editar |

El enum Java existe y se cubre en tests, pero la persistencia y la API trabajan con **string en minúsculas**.

### 1.2 Acciones que cambian (o no) el estado del concursante

| Acción | Endpoint / método | ¿Cambia estado del concursante? |
| --- | --- | --- |
| Crear | `POST /api/concursantes` → `ConcursanteService.create` | Sí: normaliza; si el usuario no puede editar programación, fuerza `grabado` |
| Editar completo | `PUT /api/concursantes/{id}` → `update` | Sí: normaliza el valor enviado (Dirección/Admin). Guión no puede alterar programación/estado |
| Parche de campo `estado` | `PATCH /api/concursantes/{id}/campo` → `updateCampo` | Sí, manual. Requiere Dirección/Admin. **Bloqueado** si `numeroPrograma != null` |
| Asignar jornada | `POST .../asignar-jornada/{jornadaId}` | **No** |
| Desasignar jornada | `DELETE .../desasignar-jornada` | **No** |
| Asignar cuestionario/combo (crear/editar) | mismo create/update | **No** al concursante; sí al cuestionario/combo (`→ grabado`; al quitar, si estaba `grabado` → `aprobado`) |
| Asignar a programa | `POST .../asignar-programa/{programaId}` → `asignarAPrograma` | **No** (conserva `grabado`/`editado`/`emitido`) |
| Desasignar de programa | `DELETE .../desasignar-programa` → `desasignarDePrograma` | Solo si estaba `programado` → `editado` |
| Reordenar en programa | `PUT .../programa/{programaId}/posicion` | **No** |
| Programa pasa a `emitido` | `ProgramaService.sincronizarEstadoConcursantesConPrograma` | Concursantes del programa → `emitido` |
| Programa sale de `emitido` | misma sync | Si el concursante estaba `emitido` → `programado` |
| Asignar/quitar en repetido | `ProgramaRepetidoService.asignar` / `quitar` | **No** (solo enlace; no toca `Concursante.estado`) |

**Requisitos para marcar `editado`:** debe existir al menos una duración válida (`duracion`, `duracionDireccion` o `duracionFinal` en formato `MM:SS` / `MMM:SS`). Validado en servidor (`validarDuracionesYEstado`) y en UI.

**Estados asignables a programa (normal o repetido):** `grabado`, `editado`, `emitido`.

### 1.3 Cascadas y efectos colaterales

1. **Programa → concursantes (única cascada fuerte):**
   - Programa a `emitido` ⇒ concursantes con ese `numero_programa` pasan a `emitido`.
   - Programa deja `emitido` ⇒ concursantes que estaban `emitido` pasan a `programado`.
   - Otros cambios de estado del programa **no** reescriben concursantes.
2. **Desasignar de programa:** solo degrada `programado` → `editado`; no promociona `grabado` a `editado`.
3. **Asignar a programa:** no muta estado; escribe `numero_programa`, `orden_escaleta` y fila en `programas_concursantes`.
4. **Jornada:** no altera el estado del concursante. Sí puede alterar estados de cuestionarios/combos vía `JornadaService` (fuera del alcance directo de esta ficha).
5. **Cuestionario/combo al asignar al concursante:** `aprobado`/`adjudicado` → `grabado`; al desasignar/sustituir, si estaba `grabado` → `aprobado`.
6. **Filtro “emitido/repetido” en disponibles** (`SalidasConcursante`): no es el campo `estado`; cuenta salidas en programas/repetidos. **No reescribe** el estado.

### 1.4 Diagrama — concursantes

```mermaid
stateDiagram-v2
  [*] --> grabado: create (default / normalización)
  grabado --> editado: PATCH/PUT manual\n(con duración válida)
  grabado --> archivado: PATCH/PUT manual
  editado --> grabado: PATCH/PUT manual
  archivado --> grabado: PATCH/PUT manual
  archivado --> editado: PATCH/PUT manual

  grabado --> emitido: cascada programa→emitido
  editado --> emitido: cascada programa→emitido
  programado --> emitido: cascada programa→emitido

  emitido --> programado: cascada programa sale de emitido
  programado --> editado: desasignar de programa

  note right of grabado
    Asignar a programa NO cambia estado.
    Con numeroPrograma el estado
    no se puede editar a mano.
  end note
```

```mermaid
flowchart LR
  subgraph manual["Cambios manuales"]
    C1[POST/PUT/PATCH concursante]
  end
  subgraph asignacion["Asignación"]
    A1[Asignar programa / jornada / combo / cuestionario]
  end
  subgraph auto["Automáticos sobre concursante.estado"]
    S1[Programa → emitido]
    S2[Programa deja emitido]
    S3[Desasignar: programado→editado]
  end
  C1 --> EST[(estado)]
  A1 -.->|sin cambio de estado concursante| EST
  S1 --> EST
  S2 --> EST
  S3 --> EST
```

---

## 2. Programas (y programas repetidos)

### 2.1 Estados posibles

Mismo enum compartido `Programa.EstadoPrograma`:

| Valor | Schema `programas.estado` / `programas_repetidos.estado` |
| --- | --- |
| `borrador` | sí |
| `grabado` | sí |
| `editado` | sí |
| `programado` | sí |
| `emitido` | sí |

Definidos en:

- `src/main/java/com/lsnls/entity/Programa.java` (`EstadoPrograma`)
- `src/main/resources/schema.sql` (ENUM en ambas tablas)
- `ProgramaRepetido.estado` reutiliza `Programa.EstadoPrograma`

**Alta por defecto:**

- Programa normal: `borrador` si no se indica (`aplicarEstadoPorDefectoSiFalta`).
- Programa repetido: `editado` si el DTO no trae estado; si trae `editado`, valida que los concursantes enlazados estén editados.

### 2.2 Acciones que modifican el estado

| Acción | Endpoint | Comportamiento |
| --- | --- | --- |
| Crear programa | `POST /api/programas` | Estado del DTO o `borrador`. **No** llama a `Programa.actualizarEstado()` |
| Update completo | `PUT /api/programas/{id}` | Persiste el estado enviado; **sin** sync de concursantes |
| Parche campo | `PATCH /api/programas/{id}/campo` | Si viene `estado`, lo aplica. Pasar a `editado` exige concursantes editados. Luego `sincronizarEstadoConcursantesConPrograma` |
| UI selector estado | `programas.js` → `actualizarEstadoPrograma` | Llama al PATCH anterior (normal o repetido) |
| Crear repetido | `POST /api/programas-repetidos` | Default `editado` (o el estado del DTO) |
| Parche repetido | `PATCH /api/programas-repetidos/{id}/campo` | Estado manual; a `editado` exige concursantes editados. **No** sincroniza estado de concursantes |
| Fecha emisión en UI (solo repetido) | `actualizarFechaEmision(..., repetido=true)` | Si el repetido está en `editado` y se pone fecha, el **cliente** añade `estado: programado` en el mismo PATCH |

`Programa.actualizarEstado()` (heurística por `fechaEmision` / `duracionAcumulada` / `resultadoAcumulado`) **existe en la entidad** pero **no se invoca** desde los servicios de persistencia; solo tests unitarios. El texto de ayuda del modal de alta (“se actualiza automáticamente…”) está desfasado respecto al backend.

**Bloqueos por estado:**

- Programa `emitido`: no admin no puede editar campos distintos de `estado` (hay que cambiar estado para desbloquear).
- Borrar programa: no admin no puede si está `programado` o `emitido`.
- Repetido `emitido`: no admin no edita ni elimina.
- Añadir/quitar concursantes en programa `emitido`: bloqueado salvo admin.

### 2.3 Relación con concursantes / jornadas

- **Programa normal ↔ concursantes:** vía `numero_programa` + tabla `programas_concursantes`. Sync de estado solo al entrar/salir de `emitido` (ver §1.3).
- **Programa repetido ↔ concursantes:** solo tabla `programas_repetidos_concursantes`. Asignar/quitar **no** cambia `Concursante.estado` ni `numero_programa`.
- **Jornadas:** no forman parte del ciclo de estados del programa.

### 2.4 Diagrama — programas

```mermaid
stateDiagram-v2
  [*] --> borrador: alta programa (default)
  [*] --> editado: alta repetido (default)

  borrador --> grabado: manual
  borrador --> editado: manual*
  borrador --> programado: manual
  borrador --> emitido: manual
  grabado --> editado: manual*
  grabado --> programado: manual
  grabado --> emitido: manual
  grabado --> borrador: manual
  editado --> programado: manual / UI repetido+fecha
  editado --> emitido: manual
  editado --> grabado: manual
  editado --> borrador: manual
  programado --> emitido: manual
  programado --> editado: manual*
  programado --> grabado: manual
  programado --> borrador: manual
  emitido --> programado: manual
  emitido --> editado: manual*
  emitido --> grabado: manual
  emitido --> borrador: manual

  note right of editado
    * Exige que todos los concursantes
    del programa/repetido estén en editado
  end note
```

```mermaid
sequenceDiagram
  actor U as Usuario
  participant UI as programas.js
  participant API as ProgramaService.updateCampo
  participant C as Concursantes

  U->>UI: cambia estado a emitido
  UI->>API: PATCH { estado: emitido }
  API->>C: estado → emitido

  U->>UI: cambia estado desde emitido a programado
  UI->>API: PATCH { estado: programado }
  API->>C: emitido → programado
```

---

## 3. Tabla resumen

| Acción | Endpoint / UI | Estado origen | Estado destino | Notas |
| --- | --- | --- | --- | --- |
| Crear concursante | `POST /api/concursantes` / modal | — | `grabado` (o el elegido, normalizado) | Guión fuerza `grabado`. `borrador`→`grabado` |
| Editar concursante | `PUT /api/concursantes/{id}` | cualquiera editable | valor del form (normalizado) | Guión no cambia programación/estado |
| Cambiar estado inline | `PATCH /api/concursantes/{id}/campo` / select tabla | p.ej. `grabado` | `editado` / `archivado` / … | Bloqueado si está en programa; `editado` requiere duración |
| Asignar a programa | `POST /api/concursantes/{id}/asignar-programa/{programaId}` | `grabado`/`editado`/`emitido` | **sin cambio** | Programa no emitido (salvo admin) |
| Desasignar de programa | `DELETE /api/concursantes/{id}/desasignar-programa` | `programado` | `editado` | Otros estados se conservan |
| Asignar jornada | `POST .../asignar-jornada/{jornadaId}` | cualquiera | **sin cambio** | — |
| Asignar cuestionario/combo | create/update concursante | — | (del material) → `grabado` | Al quitar: `grabado`→`aprobado` |
| Crear programa | `POST /api/programas` / modal | — | `borrador` (default) | Select deshabilitado en UI de alta |
| Cambiar estado programa | `PATCH /api/programas/{id}/campo` / select | cualquiera del enum | cualquiera del enum | A `editado`: concursantes deben estar editados |
| Emitir programa | mismo PATCH | ≠ `emitido` | `emitido` | Cascada: concursantes → `emitido` |
| Des-emitir programa | mismo PATCH | `emitido` | otro (p.ej. `programado`) | Cascada: concursantes `emitido` → `programado` |
| Crear repetido | `POST /api/programas-repetidos` | — | `editado` (default) o DTO | Si se pide `editado`, valida concursantes |
| Cambiar estado repetido | `PATCH /api/programas-repetidos/{id}/campo` | cualquiera | pedido | **Sin** sync de concursantes |
| Fecha emisión + repetido `editado` | UI `actualizarFechaEmision` | `editado` | `programado` | Lo fuerza el **cliente**, no el servicio |
| Asignar a repetido | `POST /api/programas-repetidos/{id}/concursantes/{cid}` | `grabado`/`editado`/`emitido` | **sin cambio** | Solo enlace |

No hay grafo de transiciones restringido en servidor para programa/concursante (cualquier valor del enum/string permitido puede enviarse, con las validaciones puntuales anteriores). Admin puede saltarse varios bloqueos de edición/borrado.

---

## 4. Archivos clave (rutas relativas a `lsnls/`)

| Área | Ruta |
| --- | --- |
| Enum concursante | `src/main/java/com/lsnls/entity/EstadoConcursante.java` |
| Entidad concursante | `src/main/java/com/lsnls/entity/Concursante.java` |
| Servicio concursante | `src/main/java/com/lsnls/service/ConcursanteService.java` |
| Controller concursante | `src/main/java/com/lsnls/controller/ConcursanteController.java` |
| UI concursantes | `src/main/resources/static/js/concursantes.js`, `.../static/concursantes.html` |
| Enum/entidad programa | `src/main/java/com/lsnls/entity/Programa.java` |
| Servicio programa | `src/main/java/com/lsnls/service/ProgramaService.java` |
| Validación “todos editados” | `src/main/java/com/lsnls/service/EstadoEditadoPrograma.java` |
| Controller programa | `src/main/java/com/lsnls/controller/ProgramaController.java` |
| Entidad repetido | `src/main/java/com/lsnls/entity/ProgramaRepetido.java` |
| Servicio repetido | `src/main/java/com/lsnls/service/ProgramaRepetidoService.java` |
| Controller repetido | `src/main/java/com/lsnls/controller/ProgramaRepetidoController.java` |
| UI programas | `src/main/resources/static/js/programas.js`, `.../static/programas.html` |
| Filtro salidas (no es estado) | `src/main/java/com/lsnls/service/SalidasConcursante.java` |
| Permisos edición | `src/main/java/com/lsnls/service/AuthorizationService.java` |
| Schema SQL | `src/main/resources/schema.sql` |
| Transiciones (combo/cuestionario) | `src/main/java/com/lsnls/config/TransicionesEstado.java` |
