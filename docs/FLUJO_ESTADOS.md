# Flujo de estados: concursantes y programas

Documento del comportamiento **actual** tras desactivar las transiciones automáticas de programa y endurecer la asignación a un solo programa.

## Resumen de reglas

| Regla | Comportamiento |
| --- | --- |
| Asignar a programa | **No** cambia el `estado` del concursante |
| Picker / disponibles | Solo quien **no** tiene `numero_programa` ni fila en `programas_concursantes` |
| Un programa por concursante | El API rechaza asignar si ya está en otro programa |
| Estado del programa | **Solo manual** (`updateCampo({ estado })` / selector UI) |
| Desasignar | Solo degrada `programado` → `editado`; el resto se conserva |
| Sync al emitir | Programa → `emitido` marca concursantes `emitido`; salir de `emitido` los pasa a `programado` |

---

## Concursante

Estados relevantes para programas normales: `grabado`, `editado`, `emitido` (también puede existir `programado` tras sync o reglas previas).

```mermaid
flowchart TD
  subgraph ciclo["Ciclo habitual del concursante"]
    G[grabado]
    E[editado]
    P[programado]
    EM[emitido]
    G -->|"edición manual / flujo de producción"| E
    E -->|"solo si el programa pasa a emitido"| EM
    P -->|"programa pasa a emitido"| EM
    EM -->|"programa deja de estar emitido"| P
  end

  subgraph asignacion["Asignación a programa"]
    A[Asignar a programa]
    D[Desasignar de programa]
  end

  G -.->|"estado intacto"| A
  E -.->|"estado intacto"| A
  EM -.->|"estado intacto"| A
  A -->|"set numero_programa + enlace"| PROG[En un programa]
  PROG --> D
  D -->|"solo si era programado → editado"| E
  D -->|"grabado / editado / emitido: sin cambio"| G
```

### Asignar

- Requisitos: estado asignable (`grabado` / `editado` / `emitido`) y programa no emitido.
- Efecto: escribe `numero_programa`, `orden_escaleta` y fila en `programas_concursantes`.
- **No** llama a ninguna transición de estado del concursante.

### Desasignar

- Limpia ficha y enlace.
- Única mutación de estado: `programado` → `editado`.

### Picker de disponibles (programa normal)

```mermaid
flowchart LR
  ALL[Concursantes grabado/editado/emitido] --> F1{numero_programa IS NULL?}
  F1 -->|no| OUT[Fuera del picker]
  F1 -->|sí| F2{¿Fila en programas_concursantes?}
  F2 -->|sí| OUT
  F2 -->|no| IN[Aparece en disponibles]
```

Defensa en capas:

1. Consulta JPA `findDisponiblesParaProgramaWithSearch`.
2. Filtro cliente: oculta quien traiga `numeroPrograma`.
3. `asignarAPrograma` lanza error si ya está en otro programa (ficha u enlace).

> Los **programas repetidos** usan otro endpoint (`findDisponiblesParaRepetido`): permiten concursantes ya usados en programas normales; solo excluyen a quien ya está en *ese* repetido.

---

## Programa

Estados: `borrador`, `grabado`, `editado`, `programado`, `emitido`.

```mermaid
stateDiagram-v2
  [*] --> borrador: alta (por defecto si no se indica)
  borrador --> grabado: manual
  borrador --> editado: manual*
  borrador --> programado: manual
  borrador --> emitido: manual
  grabado --> editado: manual*
  grabado --> programado: manual
  grabado --> emitido: manual
  editado --> programado: manual
  editado --> emitido: manual
  programado --> emitido: manual
  emitido --> programado: manual
  emitido --> editado: manual*
  emitido --> grabado: manual
  emitido --> borrador: manual

  note right of editado
    * Pasar a editado exige
    que todos los concursantes
    del programa estén editados
  end note
```

### Qué ya **no** ocurre automáticamente

Antes, `Programa.actualizarEstado()` podía recalcular el estado según:

- `fechaEmision` → `programado`
- `duracionAcumulada` → `editado`
- `resultadoAcumulado` → `grabado`
- (sin datos) → `borrador`

Eso se invocaba en `create` / `update` / `updateCampo` (y el cliente tras cambiar duraciones/resultados de concursantes).

**Ahora:** create/update/updateCampo **no** llaman a `actualizarEstado()`. Cambiar fecha, duración acumulada o resultado **no** mueve el estado. El método queda en la entidad solo por compatibilidad / tests unitarios del algoritmo, no como efecto lateral de persistencia.

Igual en **programas repetidos**: poner fecha de emisión ya no fuerza `editado` → `programado`.

### Sync concursantes al cambiar estado del programa (sigue activo)

```mermaid
sequenceDiagram
  actor U as Usuario
  participant API as ProgramaService.updateCampo
  participant C as Concursantes del programa

  U->>API: updateCampo({ estado: "emitido" })
  API->>C: estado → emitido (si no lo eran)
  Note over API,C: Solo si el estado del programa cambió de verdad

  U->>API: updateCampo({ estado: "programado" })<br/>(saliendo de emitido)
  API->>C: emitido → programado
```

Otros cambios de estado del programa (p. ej. `grabado` ↔ `editado`) **no** reescriben el estado de los concursantes.

---

## Mapa rápido asignación ↔ estado

```mermaid
flowchart TB
  subgraph OK["Permitido sin tocar estado del concursante"]
    A1[Asignar grabado/editado/emitido a un programa libre]
    A2[Reordenar dentro del mismo programa]
  end

  subgraph BLOQ["Bloqueado"]
    B1[Asignar a un 2º programa normal]
    B2[Aparecer en el picker si ya tiene programa]
    B3[Añadir/quitar en programa emitido<br/>salvo admin]
  end

  subgraph AUTO["Únicas mutaciones automáticas de estado concursante"]
    S1[Programa → emitido: concursantes → emitido]
    S2[Programa deja emitido: concursantes emitido → programado]
    S3[Desasignar: programado → editado]
  end
```

## Referencias de código

| Pieza | Ubicación |
| --- | --- |
| Asignar sin mutar estado | `ConcursanteService.asignarAPrograma` |
| Un solo programa | `ConcursanteService.exigirNoAsignadoAOtroPrograma` |
| Disponibles | `ConcursanteRepository.findDisponiblesParaProgramaWithSearch` |
| Desasignar | `ConcursanteService.aplicarEstadoAlDesasignarDePrograma` |
| Estado programa manual | `ProgramaService` create/update/updateCampo |
| Sync emitido | `ProgramaService.sincronizarEstadoConcursantesConPrograma` |
| Picker UI | `programas.js` (`urlConcursantesDisponibles`, filtros en memoria) |
