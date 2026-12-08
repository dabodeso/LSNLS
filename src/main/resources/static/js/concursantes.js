// Variables globales
let concursantes = [];
let programas = [];
let concursanteActual = null;

// Crear: ADMIN, GUION y DIRECCION. Editar según estado. Eliminar: ADMIN/DIRECCION
let puedeEditarConcursantes = false;
let puedeCrearConcursante = false;
let puedeEliminarConcursante = false;

// Valoraciones permitidas para guionista y dirección (solo front, no BBDD)
const VALORACIONES_PERMITIDAS = ['1', '1+', '2-', '2', '2+', '3-', '3', '3+'];

function setSelectValoracion(selectId, value) {
    const sel = document.getElementById(selectId);
    if (!sel || sel.tagName !== 'SELECT') return;
    const v = (value || '').trim();
    // Quitar opciones "extra" que no están en la lista (de ediciones anteriores con valor legacy)
    Array.from(sel.options).forEach(opt => {
        if (opt.value !== '' && !VALORACIONES_PERMITIDAS.includes(opt.value)) opt.remove();
    });
    if (v && !VALORACIONES_PERMITIDAS.includes(v)) {
        const opt = document.createElement('option');
        opt.value = v;
        opt.textContent = v;
        sel.appendChild(opt);
    }
    sel.value = v;
}

function obtenerNombreUsuarioActual() {
    const nombreAuth = authManager?.currentUser?.nombre;
    if (nombreAuth && String(nombreAuth).trim()) return String(nombreAuth).trim();
    try {
        const guardado = JSON.parse(localStorage.getItem('usuario') || '{}');
        if (guardado?.nombre && String(guardado.nombre).trim()) return String(guardado.nombre).trim();
    } catch (_) {}
    return '';
}

function fijarGuionistaFormulario(nombre) {
    const input = document.getElementById('guionista');
    if (!input) return;
    input.value = nombre || '';
    input.readOnly = true;
    input.classList.add('bg-light');
}

// Variables de paginación
let paginaActual = 0;
let tamanioPagina = 25;
let totalConcursantes = 0;
let totalPaginas = 0;
let cargando = false;
let lastScrollYConcursantes = 0;
// Jornada activa para filtrar cuestionarios/combos en los selectores (si procede)
let jornadaFiltroSeleccion = null;
let selectorModoOtrasJornadas = false;
let busquedaCuestionariosSeq = 0;
let busquedaCombosSeq = 0;
// Arrastres elegidos en el formulario, pendientes de anotar hasta guardar: { cuestionario|combo: {itemId, jornadaId} }
let arrastresPendientes = {};

// Estado de ordenación (server-side) — por defecto ID de mayor a menor
let sortByConcursantes = 'id';
let sortAscConcursantes = false;

// Flag para evitar bucles durante la búsqueda de página por URL ?id=
let buscandoConcursantePorId = false;
// Vista directa al abrir concursantes.html?id=123 desde otro módulo
let modoConcursanteDestacado = false;

// Paginación de selectores (cuestionario/combo)
let modalCuestPagina = 1;
const modalCuestPorPagina = 25;
let modalComboPagina = 1;
const modalComboPorPagina = 25;

/** Payload PUT compatible con el backend para do/undo de concursante. */
function buildConcursantePayload(src, id) {
    const concursanteId = id ?? src?.id ?? null;
    return {
        id: concursanteId,
        jornadaId: src?.jornadaId ?? null,
        diaGrabacion: src?.diaGrabacion ?? null,
        lugar: src?.lugar ?? null,
        nombre: src?.nombre ?? null,
        edad: src?.edad ?? null,
        ocupacion: src?.ocupacion ?? null,
        redesSociales: src?.redesSociales ?? null,
        cuestionarioId: src?.cuestionarioId ?? null,
        comboId: src?.comboId ?? null,
        xusoker: src?.xusoker ?? null,
        factorX: src?.factorX ?? null,
        resultado: src?.resultado ?? null,
        recP1: src?.recP1 ?? null,
        recP2: src?.recP2 ?? null,
        recP3: src?.recP3 ?? null,
        recP4: src?.recP4 ?? null,
        recP5: src?.recP5 ?? null,
        notasGrabacion: src?.notasGrabacion ?? null,
        guionista: src?.guionista ?? null,
        valoracionGuionista: src?.valoracionGuionista ?? null,
        momentosDestacados: src?.momentosDestacados ?? null,
        duracion: src?.duracion ?? null,
        duracionDireccion: src?.duracionDireccion ?? null,
        duracionFinal: src?.duracionFinal ?? null,
        valoracionFinal: src?.valoracionFinal ?? null,
        numeroPrograma: src?.numeroPrograma ?? null,
        ordenEscaleta: src?.ordenEscaleta ?? null,
        bonico: src?.bonico ?? null,
        estado: src?.estado ?? null,
        premio: src?.premio ?? null,
        foto: src?.foto ?? null,
        creditosEspeciales: src?.creditosEspeciales ?? null,
        numeroConcursante: src?.numeroConcursante ?? null
    };
}

async function refrescarListaConcursantes(paginaAntes) {
    await refrescarVistaConcursantes();
    if (!modoConcursanteDestacado && paginaAntes !== undefined && paginaAntes !== null) {
        paginaActual = paginaAntes;
    }
}

function quitarIdConcursanteDeUrl() {
    try {
        const url = new URL(window.location.href);
        url.searchParams.delete('id');
        window.history.replaceState({}, '', url.pathname + url.search + url.hash);
    } catch (_) {}
}

/** Recarga la vista actual: un solo concursante si la URL trae ?id=, si no el listado. */
async function refrescarVistaConcursantes() {
    const idUrl = obtenerIdConcursanteDesdeUrl();
    if (modoConcursanteDestacado || idUrl != null) {
        const id = idUrl || (concursantes[0] && concursantes[0].id);
        if (id != null) {
            await cargarConcursanteDestacado(id);
            return;
        }
    }
    await cargarConcursantes(true);
}

const MENSAJE_NO_DESASIGNAR_JORNADA =
    'No se puede quitar la jornada mientras el concursante tenga cuestionario o combo asignado. Desasígnalos primero.';

function concursanteTieneCuestionarioOCombo(concursante) {
    if (!concursante) return false;
    const cuestionarioId = concursante.cuestionarioId;
    const comboId = concursante.comboId;
    const tieneCuestionario = cuestionarioId != null && cuestionarioId !== '' && Number(cuestionarioId) !== 0;
    const tieneCombo = comboId != null && comboId !== '' && Number(comboId) !== 0;
    return tieneCuestionario || tieneCombo;
}

function validarPuedeDesasignarJornada(concursante) {
    if (concursanteTieneCuestionarioOCombo(concursante)) {
        throw new Error(MENSAJE_NO_DESASIGNAR_JORNADA);
    }
}

function leerCuestionarioComboDesdeFormulario() {
    const cuestionarioId = document.getElementById('cuestionario-id')?.value || null;
    const comboInput = document.getElementById('combo-id');
    const comboId = comboInput?.dataset?.comboId
        || comboInput?.value?.replace(/[^0-9]/g, '')
        || null;
    return { cuestionarioId, comboId };
}

function asegurarOpcionJornadaEnSelect(sel, jornadaId, jornadaNombre) {
    if (!sel || jornadaId == null || jornadaId === '') return null;
    const jid = String(jornadaId);
    let opt = Array.from(sel.options).find(o => String(o.value) === jid);
    if (!opt) {
        opt = document.createElement('option');
        opt.value = jid;
        opt.textContent = jornadaNombre || ('Jornada ' + jid);
        sel.insertBefore(opt, sel.options[1] || null);
    } else if (jornadaNombre && (!opt.textContent || opt.textContent === ('Jornada ' + jid))) {
        opt.textContent = jornadaNombre;
    }
    return jid;
}

function unwrapJornadaApi(resp) {
    if (!resp) return null;
    if (resp.id != null) return resp;
    if (resp.datos && resp.datos.id != null) return resp.datos;
    return null;
}

function actualizarRestriccionJornadaEnFormulario() {
    const sel = document.getElementById('jornada-select');
    if (!sel) return;
    const sinAsignar = sel.querySelector('option[value=""]');
    if (!sinAsignar) return;
    const { cuestionarioId, comboId } = leerCuestionarioComboDesdeFormulario();
    const bloqueado = concursanteTieneCuestionarioOCombo({ cuestionarioId, comboId });
    // Restaurar jornada ANTES de deshabilitar "Sin asignar": si no, el navegador
    // puede auto-seleccionar la primera jornada reciente y pisar la asignada.
    if (bloqueado && !sel.value) {
        const jid = asegurarOpcionJornadaEnSelect(
            sel,
            concursanteActual?.jornadaId,
            concursanteActual?.jornadaNombre
        );
        if (jid) sel.value = jid;
    }
    const puedeBloquearSinAsignar = bloqueado && !!sel.value;
    sinAsignar.disabled = puedeBloquearSinAsignar;
    sinAsignar.hidden = puedeBloquearSinAsignar;
    actualizarBotonesBusquedaPorJornada();
}

function jornadaIdDelFormulario() {
    const sel = document.getElementById('jornada-select');
    return (sel && sel.value) ? String(sel.value) : null;
}

function actualizarBotonesBusquedaPorJornada() {
    const hayJornada = !!jornadaIdDelFormulario();
    const titulo = hayJornada ? 'Buscar' : 'Asigna una jornada antes de buscar';
    ['btn-buscar-cuestionario', 'btn-buscar-combo', 'btn-otras-jornadas-cuestionario-form', 'btn-otras-jornadas-combo-form'].forEach((id) => {
        const btn = document.getElementById(id);
        if (!btn) return;
        btn.disabled = !hayJornada;
        btn.title = titulo;
    });
}

function exigirJornadaParaBusqueda(jornadaId, tipo) {
    if (jornadaId) return String(jornadaId);
    mostrarError(`Asigna una jornada antes de buscar ${tipo}`);
    return null;
}

async function sincronizarJornadaConcursante(concursanteId, jornadaId) {
    const objetivo = jornadaId != null && jornadaId !== '' ? jornadaId : null;
    const actual = await apiManager.get(`/api/concursantes/${concursanteId}`);
    const actualId = actual?.jornadaId ?? null;
    if (String(actualId || '') === String(objetivo || '')) return;
    if (objetivo) {
        await apiManager.post(`/api/concursantes/${concursanteId}/asignar-jornada/${objetivo}`, {});
    } else {
        validarPuedeDesasignarJornada(actual);
        await apiManager.delete(`/api/concursantes/${concursanteId}/desasignar-jornada`);
    }
}

let anclaListaConcursantes = { y: 0, left: 0, en: 0 };

function idSelectorConcursante(valor) {
    return String(valor == null ? '' : valor).replace(/[^a-zA-Z0-9_-]/g, '');
}

function selectoresFilaConcursante(concursanteId, numero) {
    const selectores = [];
    const id = idSelectorConcursante(concursanteId);
    if (id) selectores.push(`#tabla-concursantes tr[data-id="${id}"]`);
    const numeroLimpio = idSelectorConcursante(numero);
    if (numeroLimpio) selectores.push(`#tabla-concursantes tr[data-numero="${numeroLimpio}"]`);
    return selectores;
}

function numeroDeConcursante(concursanteId, explicito) {
    if (explicito != null && String(explicito).trim() !== '') return explicito;
    const fila = (concursantes || []).find(c => c && String(c.id) === String(concursanteId));
    if (fila && fila.numeroConcursante != null && String(fila.numeroConcursante).trim() !== '') {
        return fila.numeroConcursante;
    }
    return null;
}

function accionUndoConcursante(concursanteId, accion) {
    const base = accion && typeof accion === 'object' ? accion : {};
    if (concursanteId == null || concursanteId === '') return base;
    const numero = numeroDeConcursante(concursanteId, base.numeroConcursante);
    const selectores = selectoresFilaConcursante(concursanteId, numero);
    return {
        ...base,
        concursanteId,
        numeroConcursante: numero,
        scrollSelectors: (Array.isArray(base.scrollSelectors) && base.scrollSelectors.length)
            ? base.scrollSelectors
            : selectores
    };
}

function marcarAnclaUltimaAccionUndo(concursanteId) {
    if (concursanteId == null || concursanteId === '') return;
    const manager = window.UndoManager;
    const accion = manager && manager.undoStack && typeof manager.undoStack.peek === 'function'
        ? manager.undoStack.peek()
        : null;
    if (!accion || accion.concursanteId != null || accion.label !== 'Crear concursante') return;
    const decorada = accionUndoConcursante(concursanteId, accion);
    accion.concursanteId = decorada.concursanteId;
    accion.numeroConcursante = decorada.numeroConcursante;
    accion.scrollSelectors = decorada.scrollSelectors;
}

async function conAnclaUndoConcursante(concursanteId, fn) {
    const manager = window.UndoManager;
    const numero = numeroDeConcursante(concursanteId);
    const selectores = selectoresFilaConcursante(concursanteId, numero);
    if (!manager || typeof manager.record !== 'function' || selectores.length === 0) {
        return fn();
    }
    const original = manager.record.bind(manager);
    manager.record = (action) => {
        if (action && typeof action === 'object') {
            if (action.concursanteId == null) action.concursanteId = concursanteId;
            if (action.numeroConcursante == null && numero != null) action.numeroConcursante = numero;
            if (!action.scrollSelector && !(Array.isArray(action.scrollSelectors) && action.scrollSelectors.length)) {
                action.scrollSelectors = selectores.slice();
            }
        }
        return original(action);
    };
    try {
        return await fn();
    } finally {
        manager.record = original;
    }
}

function capturarAnclaListaConcursantes(forzar = false) {
    const wrapper = document.getElementById('tabla-concursantes-body-wrapper');
    const y = window.scrollY || window.pageYOffset || 0;
    const left = wrapper ? (wrapper.scrollLeft || 0) : 0;
    const ahora = Date.now();
    const reciente = (ahora - (anclaListaConcursantes.en || 0)) < 2500;
    const listaColapsada = !!document.querySelector('#tabla-concursantes .fa-spinner');
    const scrollVerticalPerdido = reciente
        && y + 8 < (anclaListaConcursantes.y || 0)
        && (anclaListaConcursantes.y || 0) > 8;
    const scrollHorizontalPerdido = reciente
        && left + 1 < (anclaListaConcursantes.left || 0)
        && (anclaListaConcursantes.left || 0) > 0
        && (listaColapsada || y < 8);
    if (!forzar && (listaColapsada || scrollVerticalPerdido || scrollHorizontalPerdido)) {
        return anclaListaConcursantes;
    }
    anclaListaConcursantes = { y, left, en: ahora };
    lastScrollYConcursantes = y;
    return anclaListaConcursantes;
}

function destinoFilaDesdeAccion(accion) {
    if (!accion) return null;
    const destino = {};
    if (accion.concursanteId != null && accion.concursanteId !== '') destino.id = accion.concursanteId;
    if (accion.numeroConcursante != null && accion.numeroConcursante !== '') destino.numero = accion.numeroConcursante;
    const selectores = [];
    if (Array.isArray(accion.scrollSelectors)) selectores.push(...accion.scrollSelectors);
    if (accion.scrollSelector) selectores.push(accion.scrollSelector);
    selectores.forEach((sel) => {
        const texto = String(sel || '');
        const id = texto.match(/data-id=["']([^"']+)["']/);
        const numero = texto.match(/data-numero=["']([^"']+)["']/);
        if (id && destino.id == null) destino.id = id[1];
        if (numero && destino.numero == null) destino.numero = numero[1];
    });
    if (destino.id == null && accion.label) {
        const enEtiqueta = String(accion.label).match(/concursante\s+(\d+)/i);
        if (enEtiqueta) destino.id = enEtiqueta[1];
    }
    if (destino.id == null && destino.numero == null) return null;
    return destino;
}

function buscarFilaConcursante(destino) {
    if (!destino || !document.querySelector) return null;
    const id = destino.id != null && destino.id !== '' ? idSelectorConcursante(destino.id) : '';
    if (id) {
        const porId = document.querySelector(`#tabla-concursantes tr[data-id="${id}"]`);
        if (porId) return porId;
    }
    const numero = destino.numero != null && destino.numero !== '' ? idSelectorConcursante(destino.numero) : '';
    if (numero) return document.querySelector(`#tabla-concursantes tr[data-numero="${numero}"]`);
    return null;
}

function aplicarPosicionListaConcursantes(ancla, destino) {
    const wrapper = document.getElementById('tabla-concursantes-body-wrapper');
    const fila = buscarFilaConcursante(destino);
    if (fila && typeof fila.scrollIntoView === 'function') {
        fila.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'auto' });
    } else if (ancla) {
        const top = ancla.y || 0;
        const leftVentana = window.scrollX || window.pageXOffset || 0;
        try {
            window.scrollTo({ top, left: leftVentana, behavior: 'auto' });
        } catch (e) {
            window.scrollTo(leftVentana, top);
        }
        const scroller = document.scrollingElement;
        if (scroller) scroller.scrollTop = top;
    }
    if (wrapper && ancla) wrapper.scrollLeft = ancla.left || 0;
}

function programarPosicionListaConcursantes(ancla, destino) {
    const aplicar = () => aplicarPosicionListaConcursantes(ancla, destino);
    aplicar();
    setTimeout(aplicar, 0);
    setTimeout(aplicar, 80);
}

function instalarEnfoqueUndoConcursantes() {
    const manager = window.UndoManager;
    if (!manager || manager.__enfoqueConcursantes) return;
    manager.__enfoqueConcursantes = true;
    const envolver = (metodo) => {
        const original = manager[metodo].bind(manager);
        manager[metodo] = async function () {
            const pila = metodo === 'redo' ? manager.redoStack : manager.undoStack;
            const accion = pila && typeof pila.peek === 'function' ? pila.peek() : null;
            const destino = destinoFilaDesdeAccion(accion);
            const ancla = capturarAnclaListaConcursantes(true);
            const ok = await original();
            if (ok) programarPosicionListaConcursantes(ancla, destino);
            return ok;
        };
    };
    envolver('undo');
    envolver('redo');
}

instalarEnfoqueUndoConcursantes();

async function ejecutarAccionConcursanteUndoable({ doAction, undoAction, label, concursanteId }) {
    await doAction();
    if (window.UndoManager) {
        window.UndoManager.record(accionUndoConcursante(concursanteId, { do: doAction, undo: undoAction, label }));
    }
}

async function registrarUndoPutConcursante(concursanteId, buildNextPayload, label, paginaAntes, extras = {}) {
    const snapshot = await apiManager.get(`/api/concursantes/${concursanteId}`);
    const prevPayload = buildConcursantePayload(snapshot, concursanteId);
    const nextPayload = typeof buildNextPayload === 'function'
        ? buildNextPayload(prevPayload, snapshot)
        : buildNextPayload;

    const aplicar = async (payload) => {
        await apiManager.put(`/api/concursantes/${concursanteId}`, payload);
        await refrescarListaConcursantes(paginaAntes);
    };

    await ejecutarAccionConcursanteUndoable({
        concursanteId,
        doAction: async () => {
            await aplicar(nextPayload);
            if (extras.alHacer) await extras.alHacer();
        },
        undoAction: async () => {
            await aplicar(prevPayload);
            if (extras.alDeshacer) await extras.alDeshacer();
        },
        label
    });
}

async function registrarUndoJornadaConcursante(concursanteId, nuevaJornadaId, label, paginaAntes) {
    const snapshot = await apiManager.get(`/api/concursantes/${concursanteId}`);
    const jornadaPrev = snapshot?.jornadaId ?? null;
    const jornadaNueva = nuevaJornadaId != null && nuevaJornadaId !== '' ? nuevaJornadaId : null;

    const aplicarJornada = async (jornadaId) => {
        await sincronizarJornadaConcursante(concursanteId, jornadaId);
        await refrescarListaConcursantes(paginaAntes);
    };

    await ejecutarAccionConcursanteUndoable({
        concursanteId,
        doAction: async () => aplicarJornada(jornadaNueva),
        undoAction: async () => aplicarJornada(jornadaPrev),
        label
    });
}

async function desasignarCuestionarioConcursante(concursanteId, paginaAntes) {
    await registrarUndoPutConcursante(
        concursanteId,
        (prev) => ({ ...prev, cuestionarioId: null }),
        `Desasignar cuestionario de concursante ${concursanteId}`,
        paginaAntes
    );
}

async function desasignarComboConcursante(concursanteId, paginaAntes) {
    await registrarUndoPutConcursante(
        concursanteId,
        (prev) => ({ ...prev, comboId: null }),
        `Desasignar combo de concursante ${concursanteId}`,
        paginaAntes
    );
}

// Columnas de programación: por defecto solo Dirección/Admin las ve; el resto puede marcarlas para consultar.
const COLUMNAS_SOLO_DIRECCION = [
    'estado',
    'momentos-destacados',
    'duracion',
    'duracion-direccion',
    'duracion-final',
    'valoracion-final',
    'numero-pgm',
    'orden-escaleta',
    'bonico'
];

const MAPEO_COLUMNAS_A_CHECKBOX = {
    'numero-concur': 'col-numero-concur',
    'jornada': 'col-jornada',
    'dia-grabacion': 'col-dia-grabacion',
    'lugar': 'col-lugar',
    'nombre': 'col-nombre',
    'foto': 'col-foto',
    'edad': 'col-edad',
    'ocupacion': 'col-ocupacion',
    'rr-ss': 'col-rr-ss',
    'cuest': 'col-cuest',
    'combo': 'col-combo',
    'xusoker': 'col-xusoker',
    'x': 'col-x',
    'resultado': 'col-resultado',
    'notas-grabacion': 'col-notas-grabacion',
    'guionista': 'col-guionista',
    'valoracion-guionista': 'col-valoracion-guionista',
    'estado': 'col-estado',
    'momentos-destacados': 'col-momentos-destacados',
    'duracion': 'col-duracion',
    'duracion-direccion': 'col-duracion-direccion',
    'duracion-final': 'col-duracion-final',
    'valoracion-final': 'col-valoracion-final',
    'numero-pgm': 'col-numero-pgm',
    'orden-escaleta': 'col-orden-escaleta',
    'bonico': 'col-bonico'
};

const CAMPOS_TABLA_SOLO_DIRECCION = new Set([
    'momentosDestacados',
    'duracion',
    'duracionDireccion',
    'duracionFinal',
    'valoracionFinal',
    'numeroPrograma',
    'ordenEscaleta',
    'bonico'
]);

function obtenerRolUsuarioActual() {
    const usuario = authManager.currentUser;
    return usuario && usuario.rol ? usuario.rol.replace('ROLE_', '').toLowerCase() : null;
}

function puedeVerColumnasDireccion(rol) {
    const r = rol !== undefined ? rol : obtenerRolUsuarioActual();
    return r === 'admin' || r === 'direccion';
}

function normalizarEstadoConcursanteUi(estado) {
    const e = (estado || '').toLowerCase();
    if (!e || e === 'borrador') return 'grabado';
    return e;
}

function puedeEditarConcursanteSegunEstado(estado) {
    const rol = obtenerRolUsuarioActual();
    if (rol === 'admin' || rol === 'direccion') return true;
    return normalizarEstadoConcursanteUi(estado) === 'grabado' && rol === 'guion';
}

const MENSAJE_SIN_PERMISO_EDICION = 'No tienes permiso para editar esto.';
let ultimoAvisoPermisoEdicion = 0;

function avisarSinPermisoEdicion() {
    const ahora = Date.now();
    if (ahora - ultimoAvisoPermisoEdicion < 800) return false;
    ultimoAvisoPermisoEdicion = ahora;
    mostrarError(Utils.avisoPermiso(MENSAJE_SIN_PERMISO_EDICION));
    return false;
}

function exigirPermisoEdicionConcursante(concursante, campo) {
    if (!puedeEditarConcursantes) {
        return avisarSinPermisoEdicion();
    }
    if (!puedeEditarConcursanteSegunEstado(concursante?.estado)) {
        return avisarSinPermisoEdicion();
    }
    if (campo && CAMPOS_TABLA_SOLO_DIRECCION.has(campo) && !puedeVerColumnasDireccion()) {
        return avisarSinPermisoEdicion();
    }
    return true;
}

function avisarSiTextareaSoloLectura(el) {
    if (el && el.readOnly) avisarSinPermisoEdicion();
}

function avisarSiSelectDeshabilitado(td) {
    const sel = td && td.querySelector('select');
    if (sel && sel.disabled) avisarSinPermisoEdicion();
}

function crearColumnasVisiblesPorDefecto(verColumnasDireccion) {
    const columnas = {
        'numero-concur': true,
        'jornada': true,
        'dia-grabacion': true,
        'lugar': true,
        'nombre': true,
        'foto': true,
        'edad': true,
        'ocupacion': true,
        'rr-ss': true,
        'cuest': true,
        'combo': true,
        'xusoker': true,
        'x': true,
        'resultado': true,
        'notas-grabacion': true,
        'guionista': true,
        'valoracion-guionista': true
    };
    COLUMNAS_SOLO_DIRECCION.forEach(col => {
        columnas[col] = verColumnasDireccion;
    });
    return columnas;
}

function aplicarRestriccionColumnasDireccion() {
    configuracionColumnas.esDireccion = puedeVerColumnasDireccion();
    return false;
}

function claseColumna(columna) {
    return MAPEO_COLUMNAS_A_CHECKBOX[columna] || '';
}

function claveConfiguracionColumnasConcursantes(rol) {
    const r = rol !== undefined ? rol : obtenerRolUsuarioActual();
    return `configuracionColumnasConcursantes_${r || 'anon'}`;
}

function guardarConfiguracionColumnasSiCambio(huboCambio) {
    if (huboCambio) {
        localStorage.setItem(claveConfiguracionColumnasConcursantes(), JSON.stringify(configuracionColumnas));
    }
}

function guardarConfiguracionColumnas() {
    localStorage.setItem(claveConfiguracionColumnasConcursantes(), JSON.stringify(configuracionColumnas));
}

// Configuración de columnas por rol
let configuracionColumnas = {
esDireccion: true,
columnasVisibles: crearColumnasVisiblesPorDefecto(true)
};

// Funciones de inicialización
function obtenerIdConcursanteDesdeUrl() {
    const id = new URLSearchParams(window.location.search).get('id');
    if (!id || !/^\d+$/.test(String(id).trim())) return null;
    return parseInt(id, 10);
}

function mostrarAvisoConcursanteDestacado(id) {
    let aviso = document.getElementById('aviso-concursante-destacado');
    if (!aviso) {
        const wrapper = document.getElementById('tabla-concursantes-body-wrapper');
        const contenedor = wrapper?.closest('.card-body') || wrapper?.parentElement;
        if (!contenedor) return;
        aviso = document.createElement('div');
        aviso.id = 'aviso-concursante-destacado';
        aviso.className = 'alert alert-info d-flex justify-content-between align-items-center py-2 mb-2';
        contenedor.insertBefore(aviso, contenedor.firstChild);
    }
    aviso.innerHTML = `
        <span><i class="fas fa-link me-1"></i> Vista directa del concursante <strong>#${id}</strong></span>
        <button type="button" class="btn btn-sm btn-outline-primary" onclick="salirModoConcursanteDestacado()">Ver listado completo</button>
    `;
    aviso.style.display = '';
}

function ocultarAvisoConcursanteDestacado() {
    const aviso = document.getElementById('aviso-concursante-destacado');
    if (aviso) aviso.style.display = 'none';
}

function salirModoConcursanteDestacado() {
    modoConcursanteDestacado = false;
    ocultarAvisoConcursanteDestacado();
    quitarIdConcursanteDeUrl();
    paginaActual = 0;
    return cargarConcursantes(true);
}

async function cargarConcursanteDestacado(id) {
    if (buscandoConcursantePorId) return;
    buscandoConcursantePorId = true;
    try {
        lastScrollYConcursantes = window.scrollY || window.pageYOffset || 0;
        cargando = true;
        mostrarEstadoCarga();

        const concursante = await apiManager.get(`/api/concursantes/${id}`);
        if (!concursante?.id) {
            mostrarError(`Concursante ${id} no encontrado`);
            modoConcursanteDestacado = false;
            ocultarAvisoConcursanteDestacado();
            quitarIdConcursanteDeUrl();
            await cargarConcursantes(true);
            return;
        }

        modoConcursanteDestacado = true;
        concursantes = [concursante];
        totalConcursantes = 1;
        totalPaginas = 1;
        paginaActual = 0;
        mostrarAvisoConcursanteDestacado(id);
        mostrarConcursantes();
        setTimeout(() => {
            const fila = document.querySelector(`#tabla-concursantes tr[data-id='${id}']`);
            if (fila) {
                fila.classList.add('table-warning');
                fila.scrollIntoView({ behavior: 'smooth', block: 'center' });
            }
        }, 100);
    } catch (error) {
        console.error('❌ [CONCURSANTES] Error al cargar concursante destacado:', error);
        mostrarError('Error al cargar concursante: ' + (error.message || error));
        modoConcursanteDestacado = false;
        ocultarAvisoConcursanteDestacado();
        quitarIdConcursanteDeUrl();
        await cargarConcursantes(true);
    } finally {
        cargando = false;
        ocultarEstadoCarga();
        actualizarPaginacion();
        buscandoConcursantePorId = false;
    }
}

async function inicializarConcursantes() {
// Detectar rol del usuario (esto también carga la configuración guardada)
detectarRolUsuario();

// Asegurar que la configuración se haya cargado antes de continuar
// cargarConfiguracionGuardada() ya se llama dentro de detectarRolUsuario(),
// pero la llamamos de nuevo aquí para asegurarnos
cargarConfiguracionGuardada();

setupEventListeners();
actualizarEncabezadosTabla();

const idUrl = obtenerIdConcursanteDesdeUrl();
if (idUrl) {
    // Una sola petición al concursante; programas/jornadas en segundo plano para formularios
    cargarProgramas().catch(e => console.warn('[CONCURSANTES] Programas en background:', e));
    await cargarConcursanteDestacado(idUrl);
} else {
    await cargarProgramas();
    await cargarConcursantes(true);
}
}

function detectarRolUsuario() {
const rol = obtenerRolUsuarioActual();
const verColumnasDireccion = puedeVerColumnasDireccion(rol);

// Crear y editar: ADMIN, GUION, DIRECCION. Verificación es solo consulta.
puedeCrearConcursante = (rol === 'admin' || rol === 'guion' || rol === 'direccion');
puedeEditarConcursantes = puedeCrearConcursante;
puedeEliminarConcursante = (rol === 'admin' || rol === 'direccion');

// Ocultar "Nuevo Concursante" si no puede crear
const btnNuevo = document.getElementById('btn-nuevo-concursante');
if (btnNuevo) btnNuevo.style.display = puedeCrearConcursante ? '' : 'none';

// Mostrar siempre el botón de configuración
const btnConfig = document.getElementById('btn-config-columnas');
if (btnConfig) {
btnConfig.style.display = 'block';
btnConfig.querySelector('i')?.classList.add('me-1');
}

configuracionColumnas.esDireccion = verColumnasDireccion;

const configGuardada = localStorage.getItem(claveConfiguracionColumnasConcursantes(rol));
if (!configGuardada) {
    configuracionColumnas.columnasVisibles = crearColumnasVisiblesPorDefecto(verColumnasDireccion);
    guardarConfiguracionColumnas();
}

cargarConfiguracionGuardada();
guardarConfiguracionColumnasSiCambio(aplicarRestriccionColumnasDireccion());
}

function aplicarConfiguracionBasica() { /* sin uso, mantenido por compatibilidad */ }

// Función para limitar estados del formulario según el rol
function limitarEstadosSegunRol() {
    const usuario = authManager.currentUser;
    const rol = usuario && usuario.rol ? usuario.rol.replace('ROLE_', '').toLowerCase() : null;
    const estadoSelect = document.getElementById('estado');
    
    if (!estadoSelect) return;
    
    // GUIÓN solo puede marcar un concursante como grabado.
    if (rol === 'guion') {
        // Guardar el valor actual
        const valorActual = estadoSelect.value;
        
        // Limpiar opciones existentes
        estadoSelect.innerHTML = '';
        
        // Agregar solo las opciones permitidas
        const opcionGrabado = document.createElement('option');
        opcionGrabado.value = 'grabado';
        opcionGrabado.textContent = 'Grabado';
        estadoSelect.appendChild(opcionGrabado);
        
        estadoSelect.value = 'grabado';
    }
    aplicarRestriccionProgramacionFormulario();
}

function aplicarRestriccionProgramacionFormulario() {
    const puede = puedeVerColumnasDireccion();
    ['numero-programa', 'bonico', 'duracion-direccion', 'duracion-final', 'momentos-destacados'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.readOnly = !puede;
    });
    ['estado', 'valoracion-final'].forEach(id => {
        const el = document.getElementById(id);
        if (el) el.disabled = !puede;
    });
}

// Carga de datos
async function cargarConcursantes(resetear = true) {
try {
        // Vista directa (?id=): la URL manda aunque el flag se haya perdido
        const idUrl = obtenerIdConcursanteDesdeUrl();
        if (modoConcursanteDestacado || idUrl != null) {
            const idDestacado = idUrl || (concursantes[0] && concursantes[0].id);
            if (idDestacado != null) {
                await cargarConcursanteDestacado(idDestacado);
                return;
            }
        }

        const anclaCarga = capturarAnclaListaConcursantes();
        // Log de entrada
        console.info('📄 [CONCURSANTES] Cargando', { paginaActual, tamanioPagina, resetear });
        
        if (!authManager.isAuthenticated()) {
            console.error('Usuario no autenticado');
            return;
        }

        if (resetear) {
            // no alterar paginaActual aquí; puede venir fijada por navegación
            concursantes = [];
        }

        cargando = true;
        mostrarEstadoCarga();

        // Obtener filtros del formulario
        const numeroConcursanteTxt = document.getElementById('filtro-numero-concursante')?.value || '';
        const estado = document.getElementById('filtro-estado-concursante')?.value || '';
        const jornadaFiltro = document.getElementById('filtro-jornada-text')?.value || '';
        const lugar = document.getElementById('filtro-lugar')?.value || '';
        const numeroProgramaTxt = document.getElementById('filtro-numero-pgm')?.value || '';
        const duracionFinalMin = document.getElementById('filtro-duracion-final-min')?.value || '';
        const duracionFinalMax = document.getElementById('filtro-duracion-final-max')?.value || '';
        const valoracionFinal = document.getElementById('filtro-valoracion-final')?.value || '';
        const bonico = document.getElementById('filtro-bonico')?.value || '';
        const busqueda = document.getElementById('buscar-concursante')?.value || '';

        const params = new URLSearchParams({
            page: paginaActual,
            size: tamanioPagina,
            sortBy: sortByConcursantes || 'id',
            sortDir: sortAscConcursantes ? 'asc' : 'desc'
        });

        // Agregar filtros a los parámetros si tienen valor
        if (numeroConcursanteTxt) params.append('numeroConcursante', numeroConcursanteTxt);
        if (estado) params.append('estado', estado);
        if (jornadaFiltro) params.append('jornada', jornadaFiltro);
        if (lugar) params.append('lugar', lugar);
        if (numeroProgramaTxt) params.append('numeroPrograma', numeroProgramaTxt);
        if (duracionFinalMin) params.append('duracionFinalMin', duracionFinalMin);
        if (duracionFinalMax) params.append('duracionFinalMax', duracionFinalMax);
        if (valoracionFinal) params.append('valoracionFinal', valoracionFinal);
        if (bonico) params.append('bonico', bonico);
        if (busqueda) params.append('busqueda', busqueda);

        const url = `/api/concursantes?${params}`;
        console.info('📄 [CONCURSANTES] Fetch', url, {
            filtros: {
                numeroConcursanteTxt,
                estado,
                jornadaFiltro,
                lugar,
                numeroProgramaTxt,
                duracionFinalMin,
                duracionFinalMax,
                valoracionFinal,
                bonico,
                busqueda
            },
            sortBy: sortByConcursantes,
            sortDir: sortAscConcursantes ? 'asc' : 'desc'
        });
        const response = await fetch(url, {
            headers: authManager.getAuthHeaders()
        });

        if (!response.ok) {
            let errorText = '';
            try { errorText = await response.text(); } catch {}
            console.error('❌ [CONCURSANTES] HTTP', response.status, errorText);
            throw new Error('Error al cargar los concursantes');
        }

        const data = await response.json();
        console.info('📄 [CONCURSANTES] Resumen respuesta', {
            number: data.number,
            size: data.size,
            totalPages: data.totalPages,
            totalElements: data.totalElements,
            pageContent: Array.isArray(data.content) ? data.content.length : 0
        });
        
        // Para paginación por páginas, siempre mostramos solo la página actual
        concursantes = data.content;
        try {
            console.info('📄 [CONCURSANTES] IDs en página', (concursantes || []).map(c => c && c.id).slice(0, 25));
        } catch {}
        
        totalConcursantes = data.totalElements;
        totalPaginas = data.totalPages;
        paginaActual = data.number;
        
mostrarConcursantes();
        aplicarPosicionListaConcursantes(anclaCarga, null);
} catch (error) {
if (error && error.message && error.message.startsWith('401')) {
// No mostrar mensaje, la redirección ya ocurre en api.js
return;
}
        console.error('❌ [CONCURSANTES] Error en carga', error);
        mostrarError('Error al cargar concursantes: ' + error.message);
    } finally {
        cargando = false;
        ocultarEstadoCarga();
        // Actualizar paginación
        actualizarPaginacion();
    }
}

async function cargarMasConcursantes() {
    if (cargando) {
        return;
    }
    
    if (paginaActual >= totalPaginas - 1) {
        return;
    }
    
    // Guardar la posición actual del scroll
    const scrollPosition = window.scrollY;
    
    paginaActual++;
    await cargarConcursantes(false);
    
    // Restaurar la posición del scroll después de cargar los concursantes
    setTimeout(() => {
        window.scrollTo(0, scrollPosition);
    }, 100);
}

function mostrarEstadoCarga() {
    const tbody = document.querySelector('#tabla-concursantes');
    if (tbody) {
        tbody.innerHTML = '<tr><td colspan="26" class="text-center"><i class="fas fa-spinner fa-spin"></i> Cargando concursantes...</td></tr>';
    }
}

function ocultarEstadoCarga() {
    // El estado de carga se oculta automáticamente cuando se muestran los concursantes
}

function actualizarPaginacion() {
    const infosEl = [
        document.getElementById('info-paginacion-concursantes'),
        document.getElementById('info-paginacion-concursantes-top')
    ].filter(Boolean);
    const paginacionEl = document.getElementById('paginacion-concursantes');
    if (!paginacionEl || infosEl.length === 0) return;

    if (modoConcursanteDestacado && concursantes.length === 1) {
        const textoDestacado = `Concursante #${concursantes[0].id} (vista directa)`;
        infosEl.forEach(el => { el.textContent = textoDestacado; });
        paginacionEl.innerHTML = '';
        return;
    }

    // Info "Mostrando X-Y de Z" (arriba y abajo)
    const inicio = totalConcursantes === 0 ? 0 : (paginaActual * tamanioPagina + 1);
    const fin = Math.min((paginaActual + 1) * tamanioPagina, totalConcursantes);
    const textoInfo = `Mostrando ${inicio}-${fin} de ${totalConcursantes} concursantes`;
    infosEl.forEach(el => { el.textContent = textoInfo; });

    paginacionEl.innerHTML = '';
    if (totalPaginas <= 1) return;

    // Primera
    const primera = document.createElement('li');
    primera.className = `page-item ${paginaActual === 0 ? 'disabled' : ''}`;
    primera.innerHTML = `<a class="page-link" href="#" onclick="irAPaginaConcursantes(0)">Primera</a>`;
    paginacionEl.appendChild(primera);

    // Anterior
    const anterior = document.createElement('li');
    anterior.className = `page-item ${paginaActual === 0 ? 'disabled' : ''}`;
    anterior.innerHTML = `<a class="page-link" href="#" onclick="irAPaginaConcursantes(${paginaActual - 1})">Anterior</a>`;
    paginacionEl.appendChild(anterior);

    // Rango central (como en preguntas)
const inicioR = Math.max(0, paginaActual - 2);
const finR = Math.min(totalPaginas - 1, paginaActual + 2);
    for (let i = inicioR; i <= finR; i++) {
        const li = document.createElement('li');
        li.className = `page-item ${i === paginaActual ? 'active' : ''}`;
        li.innerHTML = `<a class="page-link" href="#" onclick="irAPaginaConcursantes(${i}); return false;">${i + 1}</a>`;
        paginacionEl.appendChild(li);
    }

    // Siguiente
    const siguiente = document.createElement('li');
    siguiente.className = `page-item ${paginaActual === totalPaginas - 1 ? 'disabled' : ''}`;
    siguiente.innerHTML = `<a class="page-link" href="#" onclick="irAPaginaConcursantes(${paginaActual + 1})">Siguiente</a>`;
    paginacionEl.appendChild(siguiente);

    // Última
    const ultima = document.createElement('li');
    ultima.className = `page-item ${paginaActual === totalPaginas - 1 ? 'disabled' : ''}`;
    ultima.innerHTML = `<a class="page-link" href="#" onclick="irAPaginaConcursantes(${totalPaginas - 1})">Última</a>`;
    paginacionEl.appendChild(ultima);
}

function irAPaginaConcursantes(pagina) {
    if (pagina < 0 || pagina >= totalPaginas || pagina === paginaActual) return;
    paginaActual = pagina;
    cargarConcursantes(true);
}

async function cargarProgramas() {
try {
programas = await apiManager.get('/api/programas');
actualizarSelectProgramas();
actualizarSelectJornadasFiltro();
} catch (error) {
mostrarError('Error al cargar programas: ' + error.message);
}
}

// Funciones de UI
function setupEventListeners() {
const fnum = document.getElementById('filtro-numero-concursante');
const fe = document.getElementById('filtro-estado-concursante');
const fjText = document.getElementById('filtro-jornada-text');
const fl = document.getElementById('filtro-lugar');
const fpgm = document.getElementById('filtro-numero-pgm');
const fdfmin = document.getElementById('filtro-duracion-final-min');
const fdfmax = document.getElementById('filtro-duracion-final-max');
const fvalfin = document.getElementById('filtro-valoracion-final');
const fbon = document.getElementById('filtro-bonico');
const fb = document.getElementById('buscar-concursante');
if (fnum) fnum.addEventListener('keyup', filtrarConcursantes);
if (fe) fe.addEventListener('change', filtrarConcursantes);
if (fjText) fjText.addEventListener('keyup', filtrarConcursantes);
if (fl) fl.addEventListener('keyup', filtrarConcursantes);
if (fpgm) fpgm.addEventListener('keyup', filtrarConcursantes);
if (fdfmin) fdfmin.addEventListener('keyup', filtrarConcursantes);
if (fdfmax) fdfmax.addEventListener('keyup', filtrarConcursantes);
if (fvalfin) fvalfin.addEventListener('change', filtrarConcursantes);
if (fbon) fbon.addEventListener('change', filtrarConcursantes);
if (fb) fb.addEventListener('keyup', filtrarConcursantes);
}

function actualizarSelectProgramas() {
const selectPrograma = document.getElementById('programa-id');
const selectFiltro = document.getElementById('filtro-programa');

const options = programas.map(programa => 
`<option value="${programa.id}">Programa ${programa.codigo || programa.id} - ${programa.fechaEmision || 'Sin fecha'}</option>`
);

// Solo actualizar si el elemento existe (para evitar errores en diferentes páginas)
if (selectPrograma) {
selectPrograma.innerHTML = '<option value="">Seleccione un programa...</option>' + options.join('');
}
if (selectFiltro) {
selectFiltro.innerHTML = '<option value="">Todos</option>' + options.join('');
}
}

async function actualizarSelectJornadasFiltro() {
const select = document.getElementById('filtro-jornada');
if (!select) return;
try {
const data = await apiManager.get('/api/jornadas');
const jornadas = (data && data.datos) ? data.datos : (Array.isArray(data) ? data : []);
select.innerHTML = '<option value="">Todas</option>' +
jornadas.map(j => `<option value="${j.id}">${j.nombre || ('Jornada ' + j.id)}</option>`).join('');
} catch (e) {
console.warn('No se pudieron cargar jornadas para el filtro:', e);
}
}

function mostrarConcursantes(concursantesFiltrados = null) {
const lista = concursantesFiltrados || concursantes;
const tbody = document.getElementById('tabla-concursantes');

    const htmlGenerado = lista.map(concursante => {
const puedeEditarFila = puedeEditarConcursanteSegunEstado(concursante.estado);
const celdas = [];

// Nº concursante (no el id de BBDD)
if (configuracionColumnas.columnasVisibles['numero-concur']) {
celdas.push(`<td class="${claseColumna('numero-concur')}">${concursante.numeroConcursante ?? ''}</td>`);
}

// JORNADA
if (configuracionColumnas.columnasVisibles['jornada']) {
celdas.push(`<td class="${claseColumna('jornada')}" onclick="abrirSelectorJornadaParaConcursante(${concursante.id})" style="cursor: pointer; background-color: #f8f9fa;" title="${puedeEditarFila ? 'Click para seleccionar jornada' : 'Sin permiso para editar'}">
               ${concursante.jornadaNombre ? `<span class="badge bg-success">${concursante.jornadaNombre}</span>` : '<em class="text-muted">Sin asignar</em>'}
           </td>`);
}

// DÍA GRABACIÓN
if (configuracionColumnas.columnasVisibles['dia-grabacion']) {
celdas.push(`<td class="${claseColumna('dia-grabacion')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'diaGrabacion', this)">${formatearFecha(concursante.diaGrabacion)}</td>`);
}

// LUGAR
if (configuracionColumnas.columnasVisibles['lugar']) {
celdas.push(`<td class="${claseColumna('lugar')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'lugar', this)">${concursante.lugar || ''}</td>`);
}

// NOMBRE
if (configuracionColumnas.columnasVisibles['nombre']) {
celdas.push(`<td class="${claseColumna('nombre')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'nombre', this)">${concursante.nombre || ''}</td>`);
}

// FOTO
if (configuracionColumnas.columnasVisibles['foto']) {
celdas.push(`<td class="${claseColumna('foto')}" onclick="abrirExploradorFoto(${concursante.id}, event)" style="cursor: pointer;">
               ${concursante.foto ? 
                   `<img src="/uploads/${concursante.foto}" class="foto-concursante" alt="Foto del concursante">` : 
                   `<div class="campo-foto-vacio" onclick="abrirExploradorFoto(${concursante.id}, event)">
                       <i class="fas fa-camera"></i>
                       <span>Añadir foto</span>
                   </div>`
               }
           </td>`);
}

// EDAD
if (configuracionColumnas.columnasVisibles['edad']) {
celdas.push(`<td class="${claseColumna('edad')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'edad', this)">${concursante.edad || ''}</td>`);
}

// OCUPACIÓN
if (configuracionColumnas.columnasVisibles['ocupacion']) {
celdas.push(`<td class="${claseColumna('ocupacion')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'ocupacion', this)">${concursante.ocupacion || ''}</td>`);
}

// RR SS
if (configuracionColumnas.columnasVisibles['rr-ss']) {
celdas.push(`<td class="${claseColumna('rr-ss')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'redesSociales', this)">${concursante.redesSociales || ''}</td>`);
}

// CUEST
if (configuracionColumnas.columnasVisibles['cuest']) {
const cuéstOnclick = concursante.cuestionarioId
    ? `verCuestionario(${concursante.cuestionarioId}, ${concursante.id})`
    : `abrirSelectorCuestionarioParaConcursante(${concursante.id})`;
const cuéstTitle = concursante.cuestionarioId ? 'Ver cuestionario' : (puedeEditarFila ? 'Seleccionar cuestionario' : 'Sin permiso para editar');
celdas.push(`<td class="${claseColumna('cuest')}" onclick="${cuéstOnclick}" style="cursor: pointer; background-color: #f8f9fa;" title="${cuéstTitle}">
               ${concursante.cuestionarioId && concursante.cuestionarioId !== 0 ? `<span class=\"badge bg-primary\">${concursante.cuestionarioId}</span>` : '<em class=\"text-muted\">Sin asignar</em>'}
           </td>`);
}

// COMBO
if (configuracionColumnas.columnasVisibles['combo']) {
    const badgeClass = concursante.comboReciclado ? 'bg-success' : 'bg-warning';
    const comboOnclick = concursante.comboId
        ? `verCombo(${concursante.comboId}, ${concursante.id})`
        : `abrirSelectorComboParaConcursante(${concursante.id})`;
    const comboTitle = concursante.comboId ? (concursante.comboReciclado ? 'Combo reciclado' : 'Ver combo') : (puedeEditarFila ? 'Seleccionar combo' : 'Sin permiso para editar');
    celdas.push(`<td class="${claseColumna('combo')}" onclick="${comboOnclick}" style="cursor: pointer; background-color: #f8f9fa;" title="${comboTitle}">
               ${concursante.comboId && concursante.comboId !== 0 ? `<span class=\"badge ${badgeClass}\">${concursante.comboId}</span>` : '<em class=\"text-muted\">Sin asignar</em>'}
           </td>`);
}

// XUSÓKER
if (configuracionColumnas.columnasVisibles['xusoker']) {
    const opcionesXusoker = [
        '',
        'NO USÓ',
        'CONTINÚE',
        'AL VERRÉS',
        'RECICLA',
        'LLAMADA'
    ];
    const valorActualXusoker = concursante.xusoker || '';
    const htmlOpcionesXusoker = opcionesXusoker.map(v => {
        const selected = v === valorActualXusoker ? ' selected' : '';
        const label = v === '' ? '' : v;
        return `<option value="${v}"${selected}>${label}</option>`;
    }).join('');
    celdas.push(
        `<td class="${claseColumna('xusoker')}" onclick="avisarSiSelectDeshabilitado(this)">
            <select class="form-select form-select-sm xusoker-select" data-id="${concursante.id}"${puedeEditarFila ? '' : ' disabled'}>
                ${htmlOpcionesXusoker}
            </select>
        </td>`
    );
}

// X
if (configuracionColumnas.columnasVisibles['x']) {
celdas.push(`<td class="${claseColumna('x')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'factorX', this)">${concursante.factorX || ''}</td>`);
}

// RESULTADO
if (configuracionColumnas.columnasVisibles['resultado']) {
celdas.push(`<td class="${claseColumna('resultado')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'resultado', this)">${(concursante.resultado !== null && concursante.resultado !== undefined) ? formatEuro(concursante.resultado) : ''}</td>`);
}

// NOTAS GRABACIÓN
if (configuracionColumnas.columnasVisibles['notas-grabacion']) {
            const notas = concursante.notasGrabacion || '';
            const soloLectura = puedeEditarFila ? '' : ' readonly';
            celdas.push(`<td class="${claseColumna('notas-grabacion')}">
                <textarea class="form-control form-control-sm notas-grabacion-textarea" rows="3"
                    placeholder="Notas de grabación..."
                    onfocus="avisarSiTextareaSoloLectura(this)"
                    onblur="actualizarNotasGrabacion(${concursante.id}, this.value)"${soloLectura}>${escapeHtmlForTextarea(notas)}</textarea>
            </td>`);
}

// GUIONISTA
if (configuracionColumnas.columnasVisibles['guionista']) {
celdas.push(`<td class="${claseColumna('guionista')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'guionista', this)">${concursante.guionista || ''}</td>`);
}

// VALORACIÓN GUIONISTA
if (configuracionColumnas.columnasVisibles['valoracion-guionista']) {
celdas.push(`<td class="${claseColumna('valoracion-guionista')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'valoracionGuionista', this)">${concursante.valoracionGuionista || ''}</td>`);
}

// ESTADO
if (configuracionColumnas.columnasVisibles['estado']) {
    let estadoActual = (concursante.estado || 'grabado').toLowerCase();
    if (estadoActual === 'borrador' || !estadoActual) estadoActual = 'grabado';
    const asignadoAPrograma = concursante.numeroPrograma != null && concursante.numeroPrograma !== '';
    let estadosPosibles;
    if (asignadoAPrograma) {
        estadosPosibles = [estadoActual];
    } else if (estadoActual === 'grabado' || estadoActual === 'archivado') {
        estadosPosibles = ['grabado', 'editado', 'archivado'];
    } else {
        estadosPosibles = ['grabado', 'editado'];
    }
    const opcionesEstado = estadosPosibles.map(e => {
        const selected = e === estadoActual ? ' selected' : '';
        const label = e.charAt(0).toUpperCase() + e.slice(1);
        return `<option value="${e}"${selected}>${label}</option>`;
    }).join('');
    const estadoBloqueado = asignadoAPrograma || !(puedeEditarFila && puedeVerColumnasDireccion());
    celdas.push(
        `<td class="${claseColumna('estado')}" onclick="avisarSiSelectDeshabilitado(this)">
            <select class="form-select form-select-sm estado-select" data-id="${concursante.id}"${estadoBloqueado ? ' disabled' : ''}>
                ${opcionesEstado}
            </select>
        </td>`
    );
}

// MOMENTOS DESTACADOS
if (configuracionColumnas.columnasVisibles['momentos-destacados']) {
    const momentos = concursante.momentosDestacados || '';
    const puedeEditarMomentos = puedeEditarFila && puedeVerColumnasDireccion();
    const soloLecturaMomentos = puedeEditarMomentos ? '' : ' readonly';
    celdas.push(`<td class="${claseColumna('momentos-destacados')}">
                <textarea class="form-control form-control-sm momentos-destacados-textarea" rows="3"
                    placeholder="Momentos destacados..."
                    onfocus="avisarSiTextareaSoloLectura(this)"
                    onblur="actualizarMomentosDestacados(${concursante.id}, this.value)"${soloLecturaMomentos}>${escapeHtmlForTextarea(momentos)}</textarea>
            </td>`);
}

// DURACIÓN
if (configuracionColumnas.columnasVisibles['duracion']) {
            celdas.push(`<td class="${claseColumna('duracion')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'duracion', this)">${concursante.duracion || ''}</td>`);
}

// DUR. DIRECCIÓN
if (configuracionColumnas.columnasVisibles['duracion-direccion']) {
celdas.push(`<td class="${claseColumna('duracion-direccion')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'duracionDireccion', this)">${concursante.duracionDireccion || ''}</td>`);
}

// DUR. FINAL
if (configuracionColumnas.columnasVisibles['duracion-final']) {
celdas.push(`<td class="${claseColumna('duracion-final')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'duracionFinal', this)">${concursante.duracionFinal || ''}</td>`);
}

// VALORACIÓN FINAL
if (configuracionColumnas.columnasVisibles['valoracion-final']) {
celdas.push(`<td class="${claseColumna('valoracion-final')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'valoracionFinal', this)">${concursante.valoracionFinal || ''}</td>`);
}

// Nº PGM
if (configuracionColumnas.columnasVisibles['numero-pgm']) {
celdas.push(`<td class="${claseColumna('numero-pgm')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'numeroPrograma', this)">${concursante.numeroPrograma || ''}</td>`);
}

// ORDEN ESCALETA
if (configuracionColumnas.columnasVisibles['orden-escaleta']) {
celdas.push(`<td class="${claseColumna('orden-escaleta')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'ordenEscaleta', this)">${concursante.ordenEscaleta || ''}</td>`);
}

// BONICO
if (configuracionColumnas.columnasVisibles['bonico']) {
celdas.push(`<td class="${claseColumna('bonico')}" ondblclick="editarCeldaConcursante(${concursante.id}, 'bonico', this)">${concursante.bonico || ''}</td>`);
}

// ACCIONES (siempre visible)
celdas.push(`<td class="col-acciones">
           <button class="btn btn-sm btn-primary" onclick="editarConcursante(${concursante.id})" title="${puedeEditarFila ? 'Editar' : 'Sin permiso para editar'}">
               <i class="fas fa-edit"></i>
           </button>
           ${puedeEliminarConcursante ? `
           <button class="btn btn-sm btn-danger" onclick="eliminarConcursante(${concursante.id})">
               <i class="fas fa-trash"></i>
           </button>` : ''}
       </td>`);

const numeroFila = idSelectorConcursante(concursante.numeroConcursante);
const attrNumero = numeroFila ? ` data-numero="${numeroFila}"` : '';
return `<tr data-id="${concursante.id}"${attrNumero} oncontextmenu="showContextMenu(event, ${concursante.id}, 'concursante')">
           ${celdas.join('')}
       </tr>`;
    }).join('');
    
    tbody.innerHTML = htmlGenerado;
// Resaltado y scroll si hay id en la URL (solo en listado paginado normal)
if (!modoConcursanteDestacado) {
    const params = new URLSearchParams(window.location.search);
    const idDestacado = params.get('id');
    if (idDestacado) {
        setTimeout(() => {
            const fila = tbody.querySelector(`tr[data-id='${idDestacado}']`);
            if (fila) {
                fila.classList.add('table-warning');
                fila.scrollIntoView({ behavior: 'smooth', block: 'center' });
            } else if (!buscandoConcursantePorId) {
                navegarAlConcursante(parseInt(idDestacado, 10));
            }
        }, 300);
    }
}
}

// Localiza un concursante por id con una sola petición (sin recorrer todas las páginas)
async function navegarAlConcursante(idBuscado) {
    await cargarConcursanteDestacado(idBuscado);
}

function filtrarConcursantes() {
    if (modoConcursanteDestacado || obtenerIdConcursanteDesdeUrl() != null) {
        modoConcursanteDestacado = false;
        ocultarAvisoConcursanteDestacado();
        quitarIdConcursanteDeUrl();
    }
    // Reiniciar paginación y solicitar datos filtrados al backend
    paginaActual = 0;
    cargarConcursantes(true);
}

function limpiarFiltrosConcursantes() {
['filtro-numero-concursante','buscar-concursante','filtro-estado-concursante','filtro-jornada-text','filtro-lugar','filtro-numero-pgm','filtro-duracion-final-min','filtro-duracion-final-max','filtro-valoracion-final','filtro-bonico','filtro-programa','filtro-jornada','filtro-valoracion']
.forEach(id => { const el = document.getElementById(id); if (el) el.value = ''; });
    mostrarConcursantes();
    
    // Reiniciar paginación y cargar desde el servidor
    paginaActual = 0;
    cargarConcursantes(true);
}

function resetFormularioConcursanteNuevo() {
    const form = document.getElementById('form-concursante');
    if (form) form.reset();

    concursanteActual = null;
    jornadaFiltroSeleccion = null;
    modalCuestPagina = 1;
    modalComboPagina = 1;
    limpiarArrastresPendientes();

    const titulo = document.getElementById('modal-concursante-titulo');
    if (titulo) titulo.textContent = 'Nuevo Concursante';

    const concursanteId = document.getElementById('concursante-id');
    if (concursanteId) concursanteId.value = '';

    const estadoElement = document.getElementById('estado');
    if (estadoElement) estadoElement.value = 'grabado';

    const comboInput = document.getElementById('combo-id');
    if (comboInput) {
        comboInput.value = '';
        comboInput.dataset.comboId = '';
    }
    const cuestionarioInput = document.getElementById('cuestionario-id');
    if (cuestionarioInput) cuestionarioInput.value = '';

    const btnReciclar = document.getElementById('btn-reciclar-combo');
    if (btnReciclar) {
        btnReciclar.style.display = 'none';
        btnReciclar.dataset.comboId = '';
    }
    actualizarBotonVerCuestionario();
    actualizarBotonVerCombo();

    limpiarFoto();
    const fotoPreview = document.getElementById('foto-preview-img');
    if (fotoPreview) fotoPreview.src = '';

    const jornadaBuscarId = document.getElementById('jornada-buscar-id');
    if (jornadaBuscarId) jornadaBuscarId.value = '';

    fijarGuionistaFormulario(obtenerNombreUsuarioActual());
}

function mostrarFormularioConcursante() {
if (!puedeCrearConcursante) {
    avisarSinPermisoEdicion();
    return;
}
resetFormularioConcursanteNuevo();
// Limitar estados según rol
limitarEstadosSegunRol();
// Cargar jornadas en el desplegable
try { cargarJornadas(); } catch {}
actualizarRestriccionJornadaEnFormulario();
const modal = new bootstrap.Modal(document.getElementById('modal-concursante'));
modal.show();
}

async function editarConcursante(id) {
if (!puedeEditarConcursantes) {
    avisarSinPermisoEdicion();
    return;
}
limpiarArrastresPendientes();
try {
concursanteActual = await apiManager.get(`/api/concursantes/${id}`);
if (!puedeEditarConcursanteSegunEstado(concursanteActual?.estado)) {
    avisarSinPermisoEdicion();
    return;
}
document.getElementById('modal-concursante-titulo').textContent = 'Editar Concursante';
const form = document.getElementById('form-concursante');
form.reset();

// Campos básicos
document.getElementById('concursante-id').value = concursanteActual.id;

// Asignar jornada al select si existe (cargar solo 5 y seleccionar la del concursante si está)
await cargarJornadas();
const jornadaSel = document.getElementById('jornada-select');
if (jornadaSel) {
    if (concursanteActual.jornadaId) {
        // La lista solo trae 5 recientes: asegurar opción con datos del concursante
        // (el GET /api/jornadas/{id} viene envuelto en ApiResponse.datos).
        let etiqueta = concursanteActual.jornadaNombre || null;
        try {
            const j = unwrapJornadaApi(await apiManager.get(`/api/jornadas/${concursanteActual.jornadaId}`));
            if (j) {
                etiqueta = `${j.nombre || ('Jornada ' + j.id)}${j.fechaJornada ? ' - ' + new Date(j.fechaJornada).toLocaleDateString('es-ES') : ''}`;
            }
        } catch {}
        const jid = asegurarOpcionJornadaEnSelect(jornadaSel, concursanteActual.jornadaId, etiqueta);
        jornadaSel.value = jid || '';
    } else {
        jornadaSel.value = '';
    }
}

// CORREGIR: formatear fecha correctamente para input type="date"
if (concursanteActual.diaGrabacion) {
// Si viene como string "YYYY-MM-DD" o como array [año, mes, día]
let fechaFormateada = '';
if (Array.isArray(concursanteActual.diaGrabacion)) {
// Formato array [2024, 1, 15] -> "2024-01-15"
const [año, mes, día] = concursanteActual.diaGrabacion;
fechaFormateada = `${año}-${mes.toString().padStart(2, '0')}-${día.toString().padStart(2, '0')}`;
} else if (typeof concursanteActual.diaGrabacion === 'string') {
// Ya viene en formato correcto "YYYY-MM-DD"
fechaFormateada = concursanteActual.diaGrabacion;
}
document.getElementById('dia-grabacion').value = fechaFormateada;
}

document.getElementById('lugar-concursante').value = concursanteActual.lugar || '';
document.getElementById('nombre-concursante').value = concursanteActual.nombre || '';
document.getElementById('edad-concursante').value = concursanteActual.edad || '';
document.getElementById('ocupacion').value = concursanteActual.ocupacion || '';
document.getElementById('redes-sociales').value = concursanteActual.redesSociales || '';

// CORREGIR: usar cuestionarioId en lugar de cuestionario.id
document.getElementById('cuestionario-id').value = concursanteActual.cuestionarioId || '';
actualizarBotonVerCuestionario();

// CORREGIR: usar comboId en lugar de combo.id
const comboId = concursanteActual.comboId || '';
if (comboId) {
    actualizarComboEnFormulario(comboId);
} else {
    document.getElementById('combo-id').value = '';
    document.getElementById('combo-id').dataset.comboId = '';
    actualizarBotonVerCombo();
    actualizarBotonReciclarCombo(null);
}

document.getElementById('xusoker').value = concursanteActual.xusoker || '';
document.getElementById('factor-x').value = concursanteActual.factorX || '';
document.getElementById('resultado').value = concursanteActual.resultado || '';
document.getElementById('rec-p1').value = concursanteActual.recP1 || '';
document.getElementById('rec-p2').value = concursanteActual.recP2 || '';
document.getElementById('rec-p3').value = concursanteActual.recP3 || '';
document.getElementById('rec-p4').value = concursanteActual.recP4 || '';
document.getElementById('rec-p5').value = concursanteActual.recP5 || '';
document.getElementById('notas-grabacion').value = concursanteActual.notasGrabacion || '';
fijarGuionistaFormulario(concursanteActual.guionista || obtenerNombreUsuarioActual());
setSelectValoracion('valoracion-guionista', concursanteActual.valoracionGuionista);
document.getElementById('momentos-destacados').value = concursanteActual.momentosDestacados || '';
        document.getElementById('duracion').value = concursanteActual.duracion || '';
        document.getElementById('duracion-direccion').value = concursanteActual.duracionDireccion || '';
        document.getElementById('duracion-final').value = concursanteActual.duracionFinal || '';
                console.log('⏱️ DEBUG - Valor de duración en modal:', concursanteActual.duracion);
                document.getElementById('duracion').value = concursanteActual.duracion || '';
                document.getElementById('duracion-direccion').value = concursanteActual.duracionDireccion || '';
                document.getElementById('duracion-final').value = concursanteActual.duracionFinal || '';
setSelectValoracion('valoracion-final', concursanteActual.valoracionFinal);
document.getElementById('numero-programa').value = concursanteActual.numeroPrograma || '';
document.getElementById('bonico').value = concursanteActual.bonico || '';

// AÑADIR: campos faltantes
// Estado (si existe el campo en el formulario)
const estadoElement = document.getElementById('estado');
if (estadoElement) {
estadoElement.value = (!concursanteActual.estado || String(concursanteActual.estado).toLowerCase() === 'borrador')
    ? 'grabado'
    : concursanteActual.estado;
}

// Limitar estados según rol
limitarEstadosSegunRol();

// Premio (si existe el campo en el formulario)
const premioElement = document.getElementById('premio');
if (premioElement) {
premioElement.value = concursanteActual.premio || '';
}

// Foto (mostrar preview si existe)
if (concursanteActual.foto) {
    const fotoPreview = document.getElementById('foto-preview-img');
    const fotoPreviewDiv = document.getElementById('foto-preview');
    if (fotoPreview) {
        fotoPreview.src = `/uploads/${concursanteActual.foto}`;
        if (fotoPreviewDiv) {
            fotoPreviewDiv.style.display = 'block';
        }
    }
    document.getElementById('foto-nombre').value = concursanteActual.foto;
} else {
    const fotoPreviewDiv = document.getElementById('foto-preview');
    if (fotoPreviewDiv) {
        fotoPreviewDiv.style.display = 'none';
    }
    document.getElementById('foto-nombre').value = '';
}

// Créditos especiales (si existe el campo en el formulario)
const creditosElement = document.getElementById('creditos-especiales');
if (creditosElement) {
creditosElement.value = concursanteActual.creditosEspeciales || '';
}

actualizarRestriccionJornadaEnFormulario();

const modal = new bootstrap.Modal(document.getElementById('modal-concursante'));
modal.show();
} catch (error) {
mostrarError('Error al cargar concursante: ' + error.message);
}
}

/** Jornada del formulario: distingue "Sin asignar" explícito vs select vacío por opción perdida. */
function leerJornadaIdDesdeFormulario(esEdicion) {
    const sel = document.getElementById('jornada-select');
    if (!sel) {
        return esEdicion && concursanteActual?.jornadaId ? String(concursanteActual.jornadaId) : '';
    }
    const valorSelect = (sel.value || '').trim();
    if (valorSelect) {
        return valorSelect;
    }
    if (!esEdicion || !concursanteActual?.jornadaId) {
        return '';
    }
    const jid = String(concursanteActual.jornadaId);
    const existeOpcionJornada = Array.from(sel.options).some(o => String(o.value) === jid);
    // Si la jornada original sigue en el desplegable y está en "Sin asignar", fue elección del usuario
    if (sel.selectedIndex === 0 && existeOpcionJornada) {
        return '';
    }
    // Select vacío porque la opción no estaba (p. ej. solo 5 jornadas recientes): conservar
    return jid;
}

function obtenerJornadaIdParaReciclaje() {
    const sel = document.getElementById('jornada-select');
    if (sel?.value) {
        return String(sel.value);
    }
    if (jornadaFiltroSeleccion) {
        return String(jornadaFiltroSeleccion);
    }
    if (concursanteActual?.jornadaId) {
        return String(concursanteActual.jornadaId);
    }
    return null;
}

function actualizarComboEnFormulario(comboId) {
    const id = String(comboId || '');
    const input = document.getElementById('combo-id');
    if (!input) return;
    if (!id) {
        input.value = '';
        input.dataset.comboId = '';
        actualizarBotonVerCombo();
        actualizarBotonReciclarCombo(null);
        return;
    }
    input.value = `Combo #${id}`;
    input.dataset.comboId = id;
    actualizarBotonVerCombo();
    actualizarBotonReciclarCombo(id);
}

function leerIdCuestionarioFormulario() {
    const raw = document.getElementById('cuestionario-id')?.value || '';
    const id = String(raw).replace(/[^0-9]/g, '');
    return id || null;
}

function leerIdComboFormulario() {
    const input = document.getElementById('combo-id');
    return input?.dataset?.comboId
        || String(input?.value || '').replace(/[^0-9]/g, '')
        || null;
}

function actualizarBotonVerCuestionario() {
    const btn = document.getElementById('btn-ver-cuestionario');
    if (!btn) return;
    const id = leerIdCuestionarioFormulario();
    btn.style.display = id ? 'inline-block' : 'none';
    btn.dataset.cuestionarioId = id || '';
}

function actualizarBotonVerCombo() {
    const btn = document.getElementById('btn-ver-combo');
    if (!btn) return;
    const id = leerIdComboFormulario();
    btn.style.display = id ? 'inline-block' : 'none';
    btn.dataset.comboId = id || '';
}

function comboPareceReciclado(data, comboId) {
    if (concursanteActual?.comboId && String(concursanteActual.comboId) === String(comboId) && concursanteActual.comboReciclado) {
        return true;
    }
    if (!data) return false;
    return data.preguntaUsadaId != null && data.preguntaUsadaId !== '';
}

async function comboEstaReciclado(comboId) {
    if (!comboId) return false;
    if (concursanteActual?.comboId && String(concursanteActual.comboId) === String(comboId) && concursanteActual.comboReciclado) {
        return true;
    }
    try {
        const data = await apiManager.get(`/api/combos/${comboId}`);
        return comboPareceReciclado(data, comboId);
    } catch (_) {
        return false;
    }
}

async function actualizarBotonReciclarCombo(comboId) {
    const btn = document.getElementById('btn-reciclar-combo');
    if (!btn) return;
    if (!comboId) {
        btn.style.display = 'none';
        btn.dataset.comboId = '';
        return;
    }
    btn.dataset.comboId = String(comboId);
    const reciclado = await comboEstaReciclado(comboId);
    btn.style.display = reciclado ? 'none' : 'inline-block';
}

function verCuestionarioDesdeFormulario() {
    const id = leerIdCuestionarioFormulario();
    if (!id) return;
    verCuestionario(id, concursanteActual?.id || null);
}

function verComboDesdeFormulario() {
    const id = leerIdComboFormulario();
    if (!id) return;
    verCombo(id, concursanteActual?.id || null);
}

function validarComboReciclable(preguntas) {
    if (!preguntas || preguntas.length !== 3) {
        mostrarError('Solo se pueden reciclar combos con exactamente 3 preguntas');
        return false;
    }
    return true;
}

/** Foto: usa foto-nombre; null si limpiada o en creación (la subida va aparte). */
function leerFotoParaGuardar(esEdicion) {
    if (!esEdicion) {
        return null;
    }
    const fotoNombre = (document.getElementById('foto-nombre')?.value || '').trim();
    const hayArchivoNuevo = (document.getElementById('foto-concursante')?.files?.length || 0) > 0;
    if (!fotoNombre) {
        return null;
    }
    if (concursanteActual?.foto) {
        if (hayArchivoNuevo || fotoNombre === concursanteActual.foto) {
            return concursanteActual.foto;
        }
    }
    return null;
}

// Guardar concursante con gestión de errores mejorada
function fijarIdConcursanteEnUrl(id) {
    try {
        const url = new URL(window.location.href);
        url.searchParams.set('id', String(id));
        window.history.replaceState({}, '', url.pathname + url.search + url.hash);
    } catch (_) {}
}

function mostrarSoloConcursante(fresco) {
    modoConcursanteDestacado = true;
    concursantes = [fresco];
    totalConcursantes = 1;
    totalPaginas = 1;
    paginaActual = 0;
    mostrarAvisoConcursanteDestacado(fresco.id);
    mostrarConcursantes();
    actualizarPaginacion();
    const fila = document.querySelector(`#tabla-concursantes tr[data-id='${fresco.id}']`);
    if (fila) {
        fila.classList.add('table-warning');
        fila.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
}

async function pintarConcursanteGuardado(id, esNuevo) {
    if (!id) return;
    const fresco = await apiManager.get(`/api/concursantes/${id}`);
    if (!fresco || fresco.id == null) return;
    const idUrl = obtenerIdConcursanteDesdeUrl();
    const vistaDirecta = modoConcursanteDestacado || idUrl != null;
    if (vistaDirecta && esNuevo) {
        fijarIdConcursanteEnUrl(fresco.id);
        mostrarSoloConcursante(fresco);
        return;
    }
    if (vistaDirecta && (idUrl == null || Number(idUrl) === Number(fresco.id))) {
        if (idUrl == null) fijarIdConcursanteEnUrl(fresco.id);
        mostrarSoloConcursante(fresco);
        return;
    }
    const idx = concursantes.findIndex(c => c && Number(c.id) === Number(fresco.id));
    if (idx !== -1) {
        concursantes[idx] = fresco;
    } else if (esNuevo) {
        concursantes.unshift(fresco);
        if (concursantes.length > tamanioPagina) concursantes.pop();
        totalConcursantes = (totalConcursantes || 0) + 1;
        totalPaginas = Math.max(1, Math.ceil(totalConcursantes / tamanioPagina));
    } else {
        return;
    }
    mostrarConcursantes();
    actualizarPaginacion();
    const fila = document.querySelector(`#tabla-concursantes tr[data-id='${id}']`);
    if (fila) {
        fila.classList.add('table-warning');
        fila.scrollIntoView({ behavior: 'smooth', block: 'center' });
        setTimeout(() => fila.classList.remove('table-warning'), 2000);
    }
}

async function guardarConcursante() {
const form = document.getElementById('form-concursante');

// Detectar si es edición por la presencia de ID
const esEdicion = document.getElementById('concursante-id').value;
const jornadaIdFormulario = leerJornadaIdDesdeFormulario(esEdicion);
const fotoFormulario = leerFotoParaGuardar(esEdicion);
const guionistaAsignado = esEdicion
    ? ((document.getElementById('guionista')?.value || '').trim() || obtenerNombreUsuarioActual())
    : obtenerNombreUsuarioActual();
const valoracionGuionista = (document.getElementById('valoracion-guionista')?.value || '').trim();
const valoracionFinal = (document.getElementById('valoracion-final')?.value || '').trim();
const estadoFormularioRaw = (document.getElementById('estado')?.value || 'grabado').trim();
const estadoFormulario = (!estadoFormularioRaw || estadoFormularioRaw.toLowerCase() === 'borrador')
    ? 'grabado'
    : estadoFormularioRaw;

if (!valoracionGuionista) {
    mostrarError('La valoración del guionista es obligatoria');
    return;
}
const duracionesFormulario = [
    document.getElementById('duracion')?.value || '',
    document.getElementById('duracion-direccion')?.value || '',
    document.getElementById('duracion-final')?.value || ''
];
const duracionValida = valor => /^\d{1,3}:[0-5]\d$/.test(valor.trim());
if (estadoFormulario.toLowerCase() === 'editado' && !duracionesFormulario.some(duracionValida)) {
    mostrarError('Para marcar un concursante como editado debes indicar una duración válida.');
    return;
}
if (duracionesFormulario.some(valor => valor.trim() && !duracionValida(valor))) {
    mostrarError('Las duraciones deben tener formato MM:SS.');
    return;
}

// Recoge todos los campos del formulario
const datosConcursante = {
id: document.getElementById('concursante-id').value || null,
jornadaId: jornadaIdFormulario || null,
diaGrabacion: document.getElementById('dia-grabacion').value || null,
lugar: document.getElementById('lugar-concursante').value || null,
nombre: document.getElementById('nombre-concursante').value,
edad: document.getElementById('edad-concursante').value || null,
ocupacion: document.getElementById('ocupacion').value || null,
redesSociales: document.getElementById('redes-sociales').value || null,
    cuestionarioId: document.getElementById('cuestionario-id').value || null,
    comboId: (document.getElementById('combo-id')?.dataset?.comboId || document.getElementById('combo-id')?.value?.replace(/[^0-9]/g, '')) || null,
    xusoker: document.getElementById('xusoker').value || null,
    factorX: document.getElementById('factor-x').value || null,
resultado: document.getElementById('resultado').value || null,
recP1: (document.getElementById('rec-p1')?.value || '').trim() || null,
recP2: (document.getElementById('rec-p2')?.value || '').trim() || null,
recP3: (document.getElementById('rec-p3')?.value || '').trim() || null,
recP4: (document.getElementById('rec-p4')?.value || '').trim() || null,
recP5: (document.getElementById('rec-p5')?.value || '').trim() || null,
notasGrabacion: document.getElementById('notas-grabacion').value || null,
guionista: guionistaAsignado || null,
valoracionGuionista: valoracionGuionista || null,
momentosDestacados: document.getElementById('momentos-destacados').value || null,
duracion: document.getElementById('duracion').value || null,
duracionDireccion: document.getElementById('duracion-direccion').value || null,
duracionFinal: document.getElementById('duracion-final').value || null,
valoracionFinal: valoracionFinal || null,
numeroPrograma: document.getElementById('numero-programa').value || null,
bonico: document.getElementById('bonico').value || null,
// CORREGIR: enviar estado del formulario
estado: estadoFormulario || null,
// AÑADIR: campos faltantes si existen en el formulario
premio: document.getElementById('premio') ? document.getElementById('premio').value || null : null,
foto: fotoFormulario,
creditosEspeciales: document.getElementById('creditos-especiales') ? document.getElementById('creditos-especiales').value || null : null
};

if (!puedeVerColumnasDireccion()) {
    delete datosConcursante.numeroPrograma;
    delete datosConcursante.bonico;
    delete datosConcursante.duracionDireccion;
    delete datosConcursante.duracionFinal;
    delete datosConcursante.momentosDestacados;
    delete datosConcursante.valoracionFinal;
    if (esEdicion) {
        delete datosConcursante.estado;
    } else {
        datosConcursante.estado = 'grabado';
    }
}

// Debug: payload enviado
try {
    console.info('📝 [GUARDAR] Payload concursante', JSON.parse(JSON.stringify(datosConcursante)));
} catch {}

// Enviar como JSON usando apiManager o fetch
try {
const token = localStorage.getItem('token');
let response;
    const selectedJornadaId = jornadaIdFormulario;
    console.info('🔧 [GUARDAR] selectedJornadaId', selectedJornadaId);

    let snapshotPrevio = null;
    if (esEdicion) {
        // Editar concursante existente (manual do/undo con refresco UI)
        console.info('📤 [GUARDAR] PUT (manual do/undo)', `/api/concursantes/${datosConcursante.id}`);
        snapshotPrevio = await apiManager.get(`/api/concursantes/${datosConcursante.id}`);
        const prevJornada = snapshotPrevio?.jornadaId ?? null;
        const nuevaJornada = selectedJornadaId || null;
        if (prevJornada && !nuevaJornada && concursanteTieneCuestionarioOCombo(datosConcursante)) {
            mostrarError(MENSAJE_NO_DESASIGNAR_JORNADA);
            return;
        }
        const doAction = async () => {
            await apiManager.put(`/api/concursantes/${datosConcursante.id}`, datosConcursante);
            if (String(nuevaJornada || '') !== String(prevJornada || '')) {
                await sincronizarJornadaConcursante(datosConcursante.id, nuevaJornada);
            }
        };
        const undoAction = async () => {
            await apiManager.put(`/api/concursantes/${datosConcursante.id}`, snapshotPrevio);
            await sincronizarJornadaConcursante(datosConcursante.id, prevJornada);
        };
        await doAction();
        if (window.UndoManager) window.UndoManager.record(accionUndoConcursante(datosConcursante.id, { do: doAction, undo: undoAction, label: `Actualizar concursante ${datosConcursante.id}` }));
        // Simular objeto Response OK para flujo existente
        response = new Response(JSON.stringify({ ok: true }), { status: 200, headers: { 'Content-Type': 'application/json' } });
    } else {
        // Crear nuevo concursante (undoable)
        console.info('📤 [GUARDAR] POST-undoable', '/api/concursantes');
        const creado = await apiManager.postUndoable('/api/concursantes', datosConcursante, {
            label: 'Crear concursante',
            idExtractor: (r) => (r && (r.id || r?.datos?.id || r?.data?.id)) ? (r.id || r?.datos?.id || r?.data?.id) : null,
            deleteEndpointBuilder: (id) => `/api/concursantes/${id}`
        });
        const idCreadoUndo = creado && (creado.id || creado?.datos?.id || creado?.data?.id);
        marcarAnclaUltimaAccionUndo(idCreadoUndo);
        // Construir Response-like para seguir flujo
        response = new Response(JSON.stringify(creado || {}), { status: 200, headers: { 'Content-Type': 'application/json' } });
    }

if (response.ok) {
        console.info('✅ [GUARDAR] Respuesta OK', response.status);
        comboRecicladoPendienteId = null;
        jornadaReciclajePendienteId = null;
        if (!esEdicion) {
            // Creación: obtener ID creado y asignar jornada si procede
            let creadoId = null;
            try {
                const body = await response.clone().json();
                console.info('✅ [GUARDAR] Cuerpo creación', body);
                creadoId = (body && (body.id || body?.datos?.id || body?.data?.id)) ? (body.id || body?.datos?.id || body?.data?.id) : null;
            } catch (e) {
                console.warn('⚠️ [GUARDAR] No se pudo parsear el cuerpo de creación', e);
            }
            if (!creadoId) console.warn('⚠️ [GUARDAR] No se pudo determinar el ID creado');
            if (selectedJornadaId && creadoId) {
                try {
                    console.info('🔗 [GUARDAR] Asignando jornada tras crear', { creadoId, selectedJornadaId });
                    await registrarUndoJornadaConcursante(
                        creadoId,
                        selectedJornadaId,
                        `Asignar jornada a concursante ${creadoId}`,
                        0
                    );
                } catch (e) {
                    console.warn('⚠️ [GUARDAR] Error asignando jornada tras crear', e);
                }
            }
            // Mantener orden por ID; ir a primera página para ver el recién creado
            paginaActual = 0;
            // Guardar el id creado para resaltarlo después
            datosConcursante.id = creadoId;
        }

        // Subir foto si hay un archivo seleccionado
        const fotoInput = document.getElementById('foto-concursante');
        const idParaFoto = datosConcursante.id || (concursanteActual && concursanteActual.id) || null;
        if (fotoInput && fotoInput.files && fotoInput.files.length > 0 && idParaFoto) {
            try {
                await subirFotoConcursante(idParaFoto, fotoInput.files[0]);
                // Limpiar el input de foto después de subir
                fotoInput.value = '';
                document.getElementById('foto-nombre').value = '';
                document.getElementById('foto-preview').style.display = 'none';
            } catch (e) {
                console.warn('Error al subir foto:', e);
                // No bloquear el guardado si falla la foto
            }
        }
        
        await aplicarArrastresPendientes({
            cuestionario: datosConcursante.cuestionarioId,
            combo: datosConcursante.comboId
        });

        mostrarExito(esEdicion ? 'Concursante editado correctamente' : 'Concursante guardado correctamente');
        $('#modal-concursante').modal('hide');
        const idEditado = datosConcursante.id || (concursanteActual && concursanteActual.id) || idParaFoto;
        await pintarConcursanteGuardado(idEditado, !esEdicion);
} else {
        await cancelarReciclajePendiente();
        const mensaje = await Utils.mensajeDesdeResponse(response, 'guardar concursantes');
        console.error('❌ [GUARDAR] Error HTTP', { status: response.status, mensaje });
        mostrarError(mensaje);
}
} catch (err) {
console.error('❌ [GUARDAR] Excepción', err);
await cancelarReciclajePendiente();
mostrarError(Utils.mensajeErrorApi(err, 'guardar concursantes'));
}
}

// Manejar cambio de estado desde el select en la tabla
$(document).on('change', '.estado-select', async function() {
    if (!puedeVerColumnasDireccion()) {
        avisarSinPermisoEdicion();
        return;
    }
    const id = $(this).data('id');
    const nuevoEstado = $(this).val();
    const select = this;
    try {
        const snapshot = await apiManager.get(`/api/concursantes/${id}`);
        const estadoPrevio = snapshot && snapshot.estado ? snapshot.estado : null;
        if (snapshot?.numeroPrograma != null && snapshot.numeroPrograma !== '') {
            select.value = (estadoPrevio || '').toLowerCase();
            mostrarError('El estado del concursante no se puede cambiar mientras esté asignado a un programa.');
            return;
        }
        if (String(nuevoEstado).toLowerCase() === 'editado') {
            const duraciones = [snapshot?.duracion, snapshot?.duracionDireccion, snapshot?.duracionFinal];
            if (!duraciones.some(valor => /^\d{1,3}:[0-5]\d$/.test((valor || '').trim()))) {
                select.value = (estadoPrevio || '').toLowerCase();
                mostrarError('No se puede marcar como editado sin una duración válida.');
                return;
            }
        }
        // Usamos el endpoint genérico de actualización de campo
        const doAction = async () => {
            await apiManager.patch(`/api/concursantes/${id}/campo`, { estado: nuevoEstado || null });
            await pintarConcursanteGuardado(id, false);
        };
        const undoAction = async () => {
            if (estadoPrevio !== null) {
                await apiManager.patch(`/api/concursantes/${id}/campo`, { estado: estadoPrevio });
                await pintarConcursanteGuardado(id, false);
            }
        };
        await doAction();
        if (window.UndoManager) window.UndoManager.record(accionUndoConcursante(id, { do: doAction, undo: undoAction, label: `Cambiar estado concursante ${id}` }));
    } catch (e) {
        console.error('Error al cambiar estado del concursante:', e);
        // Restaurar valor previo en el select si lo conocemos
        if (typeof estadoPrevio !== 'undefined' && estadoPrevio !== null && select) {
            select.value = (estadoPrevio || '').toLowerCase();
        }
        mostrarError(Utils.mensajeErrorApi(e, 'cambiar el estado del concursante'));
    }
});

// Manejar cambio de XUSÓKER desde el select en la tabla
$(document).on('change', '.xusoker-select', async function() {
    const id = $(this).data('id');
    const filaX = concursantes.find(c => c.id === id);
    if (!puedeEditarConcursanteSegunEstado(filaX?.estado)) {
        avisarSinPermisoEdicion();
        return;
    }
    const nuevoValor = $(this).val() || null;
    const select = this;
    try {
        const snapshot = await apiManager.get(`/api/concursantes/${id}`);
        const valorPrevio = snapshot && snapshot.xusoker ? snapshot.xusoker : null;

        const doAction = async () => {
            await apiManager.patch(`/api/concursantes/${id}/campo`, { xusoker: nuevoValor });
            await pintarConcursanteGuardado(id, false);
        };
        const undoAction = async () => {
            await apiManager.patch(`/api/concursantes/${id}/campo`, { xusoker: valorPrevio });
            await pintarConcursanteGuardado(id, false);
        };

        await doAction();
        if (window.UndoManager) {
            window.UndoManager.record(accionUndoConcursante(id, {
                do: doAction,
                undo: undoAction,
                label: `Cambiar XUSÓKER concursante ${id}`
            }));
        }
    } catch (e) {
        console.error('Error al cambiar XUSÓKER del concursante:', e);
        if (typeof valorPrevio !== 'undefined' && select) {
            select.value = valorPrevio || '';
        }
        mostrarError(Utils.mensajeErrorApi(e, 'cambiar el XUSÓKER del concursante'));
    }
});

async function eliminarConcursante(id) {
    if (!puedeEliminarConcursante) {
        avisarSinPermisoEdicion();
        return;
    }
    try {
        const c = (concursantes || []).find(x => x && x.id === id);
        if (c && c.jornadaId) {
            mostrarError('No se puede eliminar un concursante con jornada asignada. Desasigna la jornada primero.');
            return;
        }
        if (!confirm('¿Está seguro de que desea eliminar este concursante?\n\nPodrás deshacerlo con Ctrl+Z durante la próxima hora.')) {
            return;
        }

        // El backend registra la operación deshacible y restaura el concursante
        // con su mismo id (y los estados de cuestionario/combo) al deshacer
        await conAnclaUndoConcursante(id, () => apiManager.deleteUndoable(`/api/concursantes/${id}`, { label: `Eliminar concursante ${id}` }));
        const eraEnlace = obtenerIdConcursanteDesdeUrl() === Number(id) || modoConcursanteDestacado;
        if (eraEnlace) {
            await salirModoConcursanteDestacado();
        } else {
            concursantes = (concursantes || []).filter(c => c && Number(c.id) !== Number(id));
            if (totalConcursantes > 0) totalConcursantes--;
            totalPaginas = Math.max(1, Math.ceil((totalConcursantes || 0) / tamanioPagina));
            mostrarConcursantes();
            actualizarPaginacion();
        }
        mostrarExito('Concursante eliminado correctamente');
    } catch (error) {
        mostrarError(Utils.mensajeErrorApi(error, 'eliminar concursantes'));
    }
}

function crearSelectValoracion(valorActual) {
    const select = document.createElement('select');
    select.className = 'form-control form-control-sm';
    const optVacio = document.createElement('option');
    optVacio.value = '';
    optVacio.textContent = '—';
    select.appendChild(optVacio);
    VALORACIONES_PERMITIDAS.forEach(v => {
        const opt = document.createElement('option');
        opt.value = v;
        opt.textContent = v;
        if (v === valorActual) opt.selected = true;
        select.appendChild(opt);
    });
    if (!VALORACIONES_PERMITIDAS.includes(valorActual) && valorActual) {
        const optActual = document.createElement('option');
        optActual.value = valorActual;
        optActual.textContent = valorActual;
        optActual.selected = true;
        select.appendChild(optActual);
    }
    return select;
}

async function editarCeldaConcursante(id, campo, td) {
const fila = concursantes.find(c => c.id === id);
if (!exigirPermisoEdicionConcursante(fila, campo)) return;
if (td.querySelector('input,select,textarea')) return;
try {
    await EditLockManager.tryAcquire('CONCURSANTE', id);
} catch (error) {
    mostrarError(error.message || 'No se puede editar este concursante ahora');
    return;
}
let candadoSuelto = false;
const soltarCandado = async () => {
    if (candadoSuelto) return;
    candadoSuelto = true;
    await EditLockManager.release('CONCURSANTE', id);
};
const valorOriginal = (td.innerText || '').trim();
let input;

if (campo === 'valoracionGuionista' || campo === 'valoracionFinal') {
    input = crearSelectValoracion(valorOriginal);
} else if (['momentosDestacados', 'notasGrabacion', 'ocupacion'].includes(campo)) {
    input = document.createElement('textarea');
    input.rows = 3;
    input.value = valorOriginal;
    input.className = 'form-control form-control-sm';
    input.style.resize = 'both';
    input.style.minWidth = '100%';
    input.style.minHeight = '4em';
} else {
// Input normal para otros campos
input = document.createElement('input');
input.type = 'text';
input.value = valorOriginal;
input.className = 'form-control form-control-sm';

if (campo === 'duracion') {
input.placeholder = 'MM:SS (ej: 25:08)';
input.type = 'text';
input.pattern = '\\d{1,3}:\\d{2}';
} else if (campo === 'edad') {
input.placeholder = 'ej: 35 o 35 28';
input.type = 'text';
} else if (['numeroConcursante', 'concursantesPorJornada', 'numeroPrograma', 'ordenEscaleta'].includes(campo)) {
input.placeholder = 'Ingrese un número';
input.type = 'number';
}
}

td.innerHTML = '';
td.appendChild(input);
input.focus();

input.addEventListener('blur', async function() {
try {
    await guardarCeldaConcursante(id, campo, input, td, valorOriginal);
} finally {
    await soltarCandado();
}
});

input.addEventListener('keydown', async function(e) {
if (e.key === 'Enter' && input.tagName !== 'TEXTAREA') {
e.preventDefault();
input.blur();
} else if (e.key === 'Escape') {
td.innerHTML = valorOriginal;
await soltarCandado();
}
});

if (input.tagName === 'SELECT') {
    input.addEventListener('change', async function() {
        try {
            await guardarCeldaConcursante(id, campo, input, td, valorOriginal);
        } finally {
            await soltarCandado();
        }
    });
}
}

async function guardarCeldaConcursante(id, campo, input, td, valorOriginal) {
const nuevoValor = (input.tagName === 'SELECT' ? input.value : input.value.trim());
if (nuevoValor === valorOriginal) {
td.innerHTML = valorOriginal;
return;
}

try {
const concursante = concursantes.find(c => c.id === id);
if (!concursante) return;

// Validar y convertir el valor según el tipo de campo
let valorConvertido = nuevoValor;

// Campos de duración - validar formato MM:SS
if (['duracion', 'duracionDireccion', 'duracionFinal'].includes(campo)) {
            console.log('⏱️ DEBUG - Guardando duración:', campo, 'valor original:', valorOriginal, 'nuevo valor:', nuevoValor);
            
if (nuevoValor === '' || nuevoValor === null) {
valorConvertido = null;
                console.log('⏱️ DEBUG - Duración vacía, estableciendo a null');
} else {
// Validar formato MM:SS
const formatoValido = /^\d{1,3}:\d{2}$/.test(nuevoValor);
if (!formatoValido) {
                    console.log('⏱️ DEBUG - Formato de duración inválido:', nuevoValor);
throw new Error('La duración debe tener formato MM:SS (ej: 25:08)');
}
// Validar que los segundos sean válidos (00-59)
const [minutos, segundos] = nuevoValor.split(':');
if (parseInt(segundos) > 59) {
                    console.log('⏱️ DEBUG - Segundos inválidos:', segundos);
throw new Error('Los segundos deben estar entre 00 y 59');
}
valorConvertido = nuevoValor; // Mantener como string
                console.log('⏱️ DEBUG - Duración validada correctamente:', valorConvertido);
}
}
// Campos numéricos enteros (excluyendo duracion y edad que ya es string)
else if (['numeroConcursante', 'concursantesPorJornada', 'numeroPrograma', 'ordenEscaleta', 'resultado'].includes(campo)) {
if (nuevoValor === '' || nuevoValor === null) {
valorConvertido = null;
} else {
const numero = parseInt(nuevoValor);
if (isNaN(numero)) {
throw new Error(`El valor "${nuevoValor}" no es un número válido para el campo ${campo}`);
}
valorConvertido = numero;
}
}
// Campo fecha - validar formato DD/MM/YYYY y convertir a ISO
else if (campo === 'diaGrabacion') {
if (nuevoValor === '' || nuevoValor === null) {
valorConvertido = null;
} else {
// Validar formato DD/MM/YYYY
const formatoValido = /^\d{2}\/\d{2}\/\d{4}$/.test(nuevoValor);
if (!formatoValido) {
throw new Error('La fecha debe tener formato DD/MM/YYYY (ej: 11/08/2025)');
}

// Convertir DD/MM/YYYY a YYYY-MM-DD (formato ISO)
const [dia, mes, año] = nuevoValor.split('/');
const fechaISO = `${año}-${mes}-${dia}`;

// Validar que la fecha sea válida
const fechaObj = new Date(fechaISO);
if (isNaN(fechaObj.getTime())) {
throw new Error('La fecha ingresada no es válida');
}

valorConvertido = fechaISO;
}
}

// Campo estado - mantener como string libre
if (campo === 'estado') {
valorConvertido = nuevoValor || null;
}

// Asignar el valor convertido
concursante[campo] = valorConvertido;

// Si el campo es programa, buscar el objeto programa
if (campo === 'programa') {
const prog = programas.find(p => p.id == valorConvertido);
concursante.programa = prog ? { id: prog.id } : null;
}

        // Construir payloads prev/next para do/undo y refrescar UI sin F5
        const snapshot = await apiManager.get(`/api/concursantes/${id}`);
        const prevPayload = buildConcursantePayload(snapshot, id);
        const nextSource = { ...snapshot, [campo]: valorConvertido };
        const nextPayload = buildConcursantePayload(nextSource, id);

        const doAction = async () => { await apiManager.put(`/api/concursantes/${id}`, nextPayload); await pintarConcursanteGuardado(id, false); };
        const undoAction = async () => { await apiManager.put(`/api/concursantes/${id}`, prevPayload); await pintarConcursanteGuardado(id, false); };

        await doAction();
        if (window.UndoManager) window.UndoManager.record(accionUndoConcursante(id, { do: doAction, undo: undoAction, label: `Actualizar concursante ${id} - ${campo}` }));
        mostrarExito('Campo actualizado correctamente');
} catch (error) {
mostrarError('Error al guardar el cambio: ' + error.message);
td.innerHTML = valorOriginal;
}
}

// Funciones de utilidad
function escapeHtmlForTextarea(text) {
    return String(text ?? '')
        .replace(/&/g, '&amp;')
        .replace(/</g, '&lt;')
        .replace(/>/g, '&gt;');
}

async function actualizarNotasGrabacion(concursanteId, notas) {
    const filaNotas = concursantes.find(c => c.id === concursanteId);
    if (!exigirPermisoEdicionConcursante(filaNotas)) return;
    try {
        const previo = concursantes.find(c => c.id === concursanteId);
        const notasPrevias = previo?.notasGrabacion ?? '';
        const notasNorm = notas ?? '';
        if (notasNorm === (notasPrevias ?? '')) return;

        const snapshot = await apiManager.get(`/api/concursantes/${concursanteId}`);
        const prevPayload = buildConcursantePayload(snapshot, concursanteId);
        const nextPayload = buildConcursantePayload(
            { ...snapshot, notasGrabacion: notasNorm || null },
            concursanteId
        );

        const doAction = async () => {
            await apiManager.put(`/api/concursantes/${concursanteId}`, nextPayload);
            const c = concursantes.find(x => x.id === concursanteId);
            if (c) c.notasGrabacion = notasNorm || null;
        };
        const undoAction = async () => {
            await apiManager.put(`/api/concursantes/${concursanteId}`, prevPayload);
            const c = concursantes.find(x => x.id === concursanteId);
            if (c) c.notasGrabacion = prevPayload.notasGrabacion;
        };

        await doAction();
        if (window.UndoManager) {
            window.UndoManager.record(accionUndoConcursante(concursanteId, {
                do: doAction,
                undo: undoAction,
                label: `Notas grabación concursante ${concursanteId}`
            }));
        }
    } catch (error) {
        mostrarError('Error al guardar notas de grabación: ' + error.message);
    }
}

async function actualizarMomentosDestacados(concursanteId, momentos) {
    const fila = concursantes.find(c => c.id === concursanteId);
    if (!exigirPermisoEdicionConcursante(fila, 'momentosDestacados')) return;
    try {
        const momentosPrevios = fila?.momentosDestacados ?? '';
        const momentosNorm = momentos ?? '';
        if (momentosNorm === (momentosPrevios ?? '')) return;

        const snapshot = await apiManager.get(`/api/concursantes/${concursanteId}`);
        const prevPayload = buildConcursantePayload(snapshot, concursanteId);
        const nextPayload = buildConcursantePayload(
            { ...snapshot, momentosDestacados: momentosNorm || null },
            concursanteId
        );

        const doAction = async () => {
            await apiManager.put(`/api/concursantes/${concursanteId}`, nextPayload);
            const c = concursantes.find(x => x.id === concursanteId);
            if (c) c.momentosDestacados = momentosNorm || null;
        };
        const undoAction = async () => {
            await apiManager.put(`/api/concursantes/${concursanteId}`, prevPayload);
            const c = concursantes.find(x => x.id === concursanteId);
            if (c) c.momentosDestacados = prevPayload.momentosDestacados;
        };

        await doAction();
        if (window.UndoManager) {
            window.UndoManager.record(accionUndoConcursante(concursanteId, {
                do: doAction,
                undo: undoAction,
                label: `Momentos destacados concursante ${concursanteId}`
            }));
        }
    } catch (error) {
        mostrarError('Error al guardar momentos destacados: ' + error.message);
    }
}

function mostrarError(mensaje) {
    Utils.mostrarToastError(mensaje);
}

function formatEuro(num) {
    try {
        const n = Number(num);
        if (isNaN(n)) return '';
        return n.toString().replace(/\B(?=(\d{3})+(?!\d))/g, '.') + ' €';
    } catch { return ''; }
}

// Fecha flexible: acepta string ISO o array [yyyy, mm, dd, HH?, MM?, SS?]
function formatFechaFlexible(f) {
    try {
        if (!f) return '';
        if (typeof f === 'string') {
            return (typeof Utils !== 'undefined' && Utils.formatearFecha) ? Utils.formatearFecha(f) : f;
        }
        if (Array.isArray(f)) {
            const y = f[0];
            const m = (f[1] || 1);
            const d = (f[2] || 1);
            const hh = f[3] || 0;
            const mm = f[4] || 0;
            const ss = f[5] || 0;
            const fecha = new Date(y, m - 1, d, hh, mm, ss);
            if (isNaN(fecha.getTime())) return '';
            const dd = String(fecha.getDate()).padStart(2, '0');
            const mm2 = String(fecha.getMonth() + 1).padStart(2, '0');
            const yyyy = fecha.getFullYear();
            return `${dd}/${mm2}/${yyyy}`;
        }
        return '';
    } catch {
        return '';
    }
}

// Vista previa de Cuestionario
let concursanteParaReemplazo = null;

function datosExtraPreguntaPreview(q) {
    if (!q) return '';
    return q.datosExtra || q.datos_extra || '';
}

function engancharClickPreguntaNuevaPestana(contenedor) {
    if (!contenedor) return;
    contenedor.querySelectorAll('tr[data-id]').forEach(fila => {
        fila.addEventListener('click', (e) => {
            if (e.target.closest('button, input, select, textarea, a')) return;
            const pid = fila.getAttribute('data-id');
            if (pid) Utils.abrirEnNuevaPestana(`preguntas.html?id=${pid}`);
        });
    });
}

async function verCuestionario(id, concursanteId) {
    try {
        if (concursanteId) concursanteParaReemplazo = concursanteId;
        console.info('[PREVIEW] Cargando cuestionario', { id, concursanteId });
        const data = await apiManager.get(`/api/cuestionarios/${id}`);
        console.info('[PREVIEW] Cuestionario recibido', { keys: Object.keys(data || {}), preguntasLen: Array.isArray(data?.preguntas) ? data.preguntas.length : 'N/A' });
        document.getElementById('preview-cuestionario-id').textContent = `#${id}`;
        const cont = document.getElementById('preview-cuestionario-contenido');
        if (cont) {
            const items = (data && data.preguntas) ? Array.from(data.preguntas) : [];
            console.info('[PREVIEW] Items cuestionario', items.slice(0, 3));
            const filas = items
                .map(item => item && (item.pregunta ? item.pregunta : (item.pregunta?.pregunta ? item.pregunta : item)))
                .filter(q => q && typeof q.pregunta === 'string' && q.pregunta.trim().length > 0)
                .map(q => {
                    const nivel = Utils.formatearNivel((q.nivel && typeof q.nivel === 'string') ? q.nivel : (q.nivel || ''));
                    const texto = q.pregunta;
                    const resp = (q.respuesta && typeof q.respuesta === 'string') ? q.respuesta : (q.respuesta || '');
                    const qid = q.id != null ? q.id : '';
                    return `<tr data-id="${qid}" style="cursor:pointer;" title="Abrir pregunta #${qid} en pestaña nueva"><td class="col-nivel-preview">${nivel || ''}</td><td class="col-pregunta-preview">${texto}</td><td class="col-respuesta-preview">${resp || ''}</td><td class="col-datos-preview">${datosExtraPreguntaPreview(q)}</td></tr>`;
                })
                .join('');
            cont.innerHTML = `
                <table class="table table-sm table-striped tabla-preview-preguntas">
                    <thead>
                        <tr><th class="col-nivel-preview">Nivel</th><th class="col-pregunta-preview">Pregunta</th><th class="col-respuesta-preview">Respuesta</th><th class="col-datos-preview">Datos extra</th></tr>
                    </thead>
                    <tbody>${filas}</tbody>
                </table>`;
            engancharClickPreguntaNuevaPestana(cont);
        }
        new bootstrap.Modal(document.getElementById('modal-preview-cuestionario')).show();
    } catch (e) {
        console.error('[PREVIEW] Error cargando cuestionario', e);
        mostrarError('No se pudo cargar el cuestionario: ' + e);
    }
}

// Vista previa de Combo
async function verCombo(id, concursanteId) {
    try {
        if (concursanteId) concursanteParaReemplazo = concursanteId;
        console.info('[PREVIEW] Cargando combo', { id, concursanteId });
        const data = await apiManager.get(`/api/combos/${id}`);
        console.info('[PREVIEW] Combo recibido', { keys: Object.keys(data || {}), preguntasLen: Array.isArray(data?.preguntas) ? data.preguntas.length : 'N/A' });
        document.getElementById('preview-combo-id').textContent = `#${id}`;
        const cont = document.getElementById('preview-combo-contenido');
        if (cont) {
            const items = (data && data.preguntas) ? Array.from(data.preguntas) : [];
            console.info('[PREVIEW] Items combo', items.slice(0, 3));
            const filas = items.map(item => {
                const q = item.pregunta ? item.pregunta : (item.pregunta?.pregunta ? item.pregunta : item);
                const nivel = Utils.formatearNivel((q.nivel && typeof q.nivel === 'string') ? q.nivel : (q.nivel || ''));
                const texto = (q.pregunta && typeof q.pregunta === 'string') ? q.pregunta : (q.pregunta || '');
                const resp = (q.respuesta && typeof q.respuesta === 'string') ? q.respuesta : (q.respuesta || '');
                const factor = item.factorMultiplicacion || item.factor || '';
                const qid = q.id != null ? q.id : item.preguntaId;
                const usada = data.preguntaUsadaId != null && qid != null && Number(data.preguntaUsadaId) === Number(qid);
                return `<tr class="${usada ? 'pregunta-combo-usada-fila' : ''}" data-id="${qid || ''}" style="cursor:pointer;" title="Abrir pregunta #${qid || ''} en pestaña nueva"><td class="col-nivel-preview">${nivel || ''}</td><td class="col-pregunta-preview">${usada ? '<span class="badge me-1" style="background:#e57373;">Usada</span>' : ''}<span class="${usada ? 'pregunta-combo-usada' : ''}">${texto || ''}</span></td><td class="col-respuesta-preview">${resp || ''}</td><td class="col-factor-preview">${factor || ''}</td><td class="col-datos-preview">${datosExtraPreguntaPreview(q)}</td></tr>`;
            }).join('');
            cont.innerHTML = `
                <table class="table table-sm table-striped tabla-preview-preguntas">
                    <thead>
                        <tr><th class="col-nivel-preview">Nivel</th><th class="col-pregunta-preview">Pregunta</th><th class="col-respuesta-preview">Respuesta</th><th class="col-factor-preview">Factor</th><th class="col-datos-preview">Datos extra</th></tr>
                    </thead>
                    <tbody>${filas}</tbody>
                </table>`;
            engancharClickPreguntaNuevaPestana(cont);
        }
        const btnPreviewReciclar = document.getElementById('btn-reciclar-combo-preview');
        if (btnPreviewReciclar) {
            btnPreviewReciclar.style.display = comboPareceReciclado(data, id) ? 'none' : '';
        }
        new bootstrap.Modal(document.getElementById('modal-preview-combo')).show();
    } catch (e) {
        console.error('[PREVIEW] Error cargando combo', e);
        mostrarError('No se pudo cargar el combo: ' + e);
    }
}

// Reciclaje parcial desde vista previa (Concursantes)
async function iniciarReciclajeParcialDesdePreview() {
    try {
        const idTxt = document.getElementById('preview-combo-id')?.textContent || '';
        const comboId = idTxt.replace('#','').trim();
        if (!comboId) {
            mostrarError('No se pudo determinar el combo');
            return;
        }
        if (await comboEstaReciclado(comboId)) {
            mostrarError('Este combo ya ha sido reciclado');
            const btnPreviewReciclar = document.getElementById('btn-reciclar-combo-preview');
            if (btnPreviewReciclar) btnPreviewReciclar.style.display = 'none';
            return;
        }
        // Cargar preguntas del combo
        const resp = await apiManager.get(`/api/combos/${comboId}/preguntas`);
        if (!(resp && resp.exito && Array.isArray(resp.datos))) {
            mostrarError('No se pudieron cargar las preguntas del combo');
            return;
        }
        const preguntas = resp.datos;

        let jornadaId = obtenerJornadaIdParaReciclaje();
        if (!jornadaId && concursanteParaReemplazo) {
            try {
                const concursante = await apiManager.get(`/api/concursantes/${concursanteParaReemplazo}`);
                if (concursante && concursante.jornadaId) {
                    jornadaId = String(concursante.jornadaId);
                }
            } catch (e) {
                console.error('Error al obtener concursante:', e);
            }
        }
        if (!jornadaId) {
            mostrarError('Selecciona una jornada en el formulario antes de reciclar el combo');
            return;
        }

        if (!validarComboReciclable(preguntas)) {
            return;
        }

        const preguntasOrdenadas = Utils.ordenarPreguntasPorMultiplicador(preguntas);

        // Construir un modal ligero para seleccionar la usada
        const html = `
            <div class="modal fade" id="modal-reciclar-desde-preview" tabindex="-1">
              <div class="modal-dialog">
                <div class="modal-content">
                  <div class="modal-header">
                    <h5 class="modal-title">Reciclar combo #${comboId}</h5>
                    <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
                  </div>
                  <div class="modal-body">
                    <p>¿Qué pregunta se usó?</p>
                    ${preguntasOrdenadas.map((p,i)=>`
                      <div class="form-check">
                        <input class="form-check-input" type="radio" name="preguntaUsada" id="pregUsada${p.id}" value="${p.id}">
                        <label class="form-check-label" for="pregUsada${p.id}">
                          ${Utils.formatearMultiplicador(Utils.extraerFactorPreguntaCombo(p)) || (i+1)}. ${p.pregunta}
                        </label>
                      </div>
                    `).join('')}
                  </div>
                  <div class="modal-footer">
                    <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Cancelar</button>
                    <button type="button" class="btn btn-warning" id="btn-confirmar-reciclaje-preview">Confirmar</button>
                  </div>
                </div>
              </div>
            </div>`;
        // Insertar si no existe
        let cont = document.getElementById('modal-reciclar-desde-preview');
        if (cont) cont.parentElement.removeChild(cont);
        const div = document.createElement('div');
        div.innerHTML = html;
        document.body.appendChild(div.firstElementChild);
        const modal = new bootstrap.Modal(document.getElementById('modal-reciclar-desde-preview'));
        modal.show();

        document.getElementById('btn-confirmar-reciclaje-preview').onclick = async () => {
            try {
                const sel = document.querySelector('input[name="preguntaUsada"]:checked');
                if (!sel) { mostrarError('Selecciona la pregunta usada'); return; }
                const preguntaUsadaId = sel.value;
                const r = await apiManager.post(`/api/jornadas/${jornadaId}/reciclar-combo-parcial/${comboId}`, { preguntaUsadaId });
                const comboHijoId = r?.datos?.comboHijoId;
                if (r && r.exito && comboHijoId) {
                    await conAnclaUndoConcursante(concursanteActual?.id, () => apiManager.registrarUndoBackend({
                        label: `Reciclaje parcial combo ${comboId}`,
                        redo: async () => {
                            await apiManager.post(`/api/jornadas/${jornadaId}/reciclar-combo-parcial/${comboId}`, { preguntaUsadaId });
                        }
                    }));
                    mostrarExito(`Combo reciclado. Se creó el combo #${comboHijoId}. Se mantiene el combo original.`);
                    bootstrap.Modal.getInstance(document.getElementById('modal-reciclar-desde-preview')).hide();
                    const prev = bootstrap.Modal.getInstance(document.getElementById('modal-preview-combo'));
                    if (prev) prev.hide();
                    if (concursanteActual && String(concursanteActual.comboId) === String(comboId)) {
                        concursanteActual.comboReciclado = true;
                    }
                    await actualizarBotonReciclarCombo(comboId);
                    if (concursanteActual?.id) await pintarConcursanteGuardado(concursanteActual.id, false);
                } else {
                    mostrarError(r?.mensaje || 'No se pudo reciclar el combo');
                }
            } catch (e) {
                mostrarError('Error al reciclar: ' + e.message);
            }
        };
    } catch (e) {
        mostrarError('No se pudo iniciar el reciclaje: ' + e.message);
    }
}

// Reemplazar desde la vista previa
function abrirSelectorCuestionarioDesdePreview() {
    const modal = bootstrap.Modal.getInstance(document.getElementById('modal-preview-cuestionario'));
    if (modal) modal.hide();
    if (concursanteParaReemplazo) {
        abrirSelectorCuestionarioParaConcursante(concursanteParaReemplazo);
    } else {
        abrirSelectorCuestionario();
    }
}

function abrirSelectorComboDesdePreview() {
    const modal = bootstrap.Modal.getInstance(document.getElementById('modal-preview-combo'));
    if (modal) modal.hide();
    if (concursanteParaReemplazo) {
        abrirSelectorComboParaConcursante(concursanteParaReemplazo);
    } else {
        abrirSelectorCombo();
    }
}

function mostrarExito(mensaje) {
    Utils.mostrarToastExito(mensaje);
}

function textosPreguntaSelector(item) {
    const q = (item && typeof item.pregunta === 'object' && item.pregunta) ? item.pregunta : item;
    const pregunta = String((q && q.pregunta) || (typeof item?.pregunta === 'string' ? item.pregunta : '') || '');
    const respuesta = String((q && q.respuesta) || item?.respuesta || '');
    return `${pregunta} ${respuesta}`.toLowerCase();
}

function coincideBusquedaIdOTexto(item, filtro) {
    if (!filtro) return true;
    if (item && item.id != null && String(item.id).toLowerCase().includes(filtro)) return true;
    const preguntas = item?.preguntas || [];
    return preguntas.some(p => textosPreguntaSelector(p).includes(filtro));
}

function resumenTextosPreguntas(items, limite = 4) {
    return (items || [])
        .map(it => {
            const q = (it && typeof it.pregunta === 'object' && it.pregunta) ? it.pregunta : it;
            return (typeof q?.pregunta === 'string') ? q.pregunta.trim() : '';
        })
        .filter(Boolean)
        .slice(0, limite);
}

function mostrarSelectorEncima(el) {
    if (!el) return null;
    if (el.parentElement !== document.body) {
        document.body.appendChild(el);
    }
    if (!el._encimaBound) {
        el._encimaBound = true;
        el.addEventListener('shown.bs.modal', () => {
            el.style.zIndex = '1080';
            const fondos = document.querySelectorAll('.modal-backdrop');
            const fondo = fondos[fondos.length - 1];
            if (fondo) fondo.style.zIndex = '1070';
        });
    }
    return bootstrap.Modal.getInstance(el) || new bootstrap.Modal(el);
}

function actualizarUiSelectorOtras(tipo) {
    const esCombo = tipo === 'combo';
    const btn = document.getElementById(esCombo ? 'btn-otras-jornadas-combo' : 'btn-otras-jornadas-cuestionario');
    const th = document.getElementById(esCombo ? 'th-jornada-combo' : 'th-jornada-cuestionario');
    const titulo = document.getElementById(esCombo ? 'titulo-selector-combo' : 'titulo-selector-cuestionario');
    if (btn) {
        btn.classList.toggle('btn-secondary', selectorModoOtrasJornadas);
        btn.classList.toggle('btn-outline-secondary', !selectorModoOtrasJornadas);
        btn.textContent = selectorModoOtrasJornadas ? 'Esta jornada' : 'Otras jornadas';
    }
    if (th) th.style.display = selectorModoOtrasJornadas ? '' : 'none';
    if (titulo) {
        if (selectorModoOtrasJornadas) {
            titulo.textContent = esCombo
                ? 'Seleccionar Combo de las jornadas de alrededor'
                : 'Seleccionar Cuestionario de las jornadas de alrededor';
        } else {
            titulo.textContent = esCombo
                ? 'Seleccionar Combo (Preguntas Multiplicadoras)'
                : 'Seleccionar Cuestionario';
        }
    }
}

function toggleSelectorOtrasJornadas(tipo) {
    selectorModoOtrasJornadas = !selectorModoOtrasJornadas;
    if (tipo === 'combo') {
        modalComboPagina = 1;
        actualizarUiSelectorOtras('combo');
        buscarCombosModal();
    } else {
        modalCuestPagina = 1;
        actualizarUiSelectorOtras('cuestionario');
        buscarCuestionariosModal();
    }
}

async function anexarNotaArrastre(tipo, itemId, jornadaId) {
    if (!jornadaId || !itemId) return;
    try {
        await apiManager.post(`/api/jornadas/${jornadaId}/arrastre/${tipo}/${itemId}`, {});
    } catch (e) {
        console.warn('No se pudo anexar la nota de arrastre', e);
        mostrarError('Se asignó, pero no se pudo anotar el arrastre: ' + (e.message || e));
    }
}

async function quitarNotaArrastre(tipo, itemId, jornadaId) {
    if (!jornadaId || !itemId) return;
    try {
        await apiManager.delete(`/api/jornadas/${jornadaId}/arrastre/${tipo}/${itemId}`);
    } catch (e) {
        console.warn('No se pudo retirar la nota de arrastre', e);
    }
}

/** El arrastre elegido en el formulario no se anota hasta que el concursante se guarda. */
function dejarArrastrePendiente(tipo, itemId, jornadaId) {
    arrastresPendientes[tipo] = { itemId, jornadaId };
}

function olvidarArrastrePendiente(tipo) {
    delete arrastresPendientes[tipo];
}

function limpiarArrastresPendientes() {
    arrastresPendientes = {};
}

async function aplicarArrastresPendientes(seleccionGuardada) {
    const pendientes = arrastresPendientes;
    limpiarArrastresPendientes();
    for (const tipo of Object.keys(pendientes)) {
        const pendiente = pendientes[tipo];
        if (!pendiente) continue;
        const seleccionado = seleccionGuardada ? seleccionGuardada[tipo] : null;
        if (String(seleccionado || '') !== String(pendiente.itemId)) continue;
        await anexarNotaArrastre(tipo, pendiente.itemId, pendiente.jornadaId);
    }
}

function unwrapListaApi(resp) {
    if (Array.isArray(resp)) return resp;
    if (resp && Array.isArray(resp.datos)) return resp.datos;
    return [];
}

// Modal selector de cuestionario
function abrirSelectorCuestionario(modoOtras = false) {
concursanteParaAsignar = null;
const jornadaId = exigirJornadaParaBusqueda(jornadaIdDelFormulario(), 'un cuestionario');
if (!jornadaId) return;
jornadaFiltroSeleccion = jornadaId;
selectorModoOtrasJornadas = !!modoOtras;
modalCuestPagina = 1;
actualizarUiSelectorOtras('cuestionario');
buscarCuestionariosModal();
mostrarSelectorEncima(document.getElementById('modal-selector-cuestionario')).show();
}

function abrirSelectorCuestionarioOtras() {
    abrirSelectorCuestionario(true);
}

async function buscarCuestionariosModal() {
const seq = ++busquedaCuestionariosSeq;
const modoOtras = !!selectorModoOtrasJornadas;
const filtro = (document.getElementById('buscador-cuestionario')?.value || '').trim().toLowerCase();
const tbodyInicio = document.getElementById('tabla-selector-cuestionario');
if (tbodyInicio) {
    tbodyInicio.innerHTML = `<tr><td colspan="${modoOtras ? 7 : 6}" class="text-center">${modoOtras ? 'Buscando en otras jornadas de la misma semana (lunes–domingo)…' : 'Buscando…'}</td></tr>`;
}

try {
let cuestionarios = [];
if (jornadaFiltroSeleccion && modoOtras) {
    const resp = await apiManager.get(`/api/jornadas/${jornadaFiltroSeleccion}/contenido-otras?tipo=cuestionarios`);
    cuestionarios = unwrapListaApi(resp);
} else if (jornadaFiltroSeleccion) {
    try {
        const jornadaResp = await apiManager.get(`/api/jornadas/${jornadaFiltroSeleccion}`);
        const jornada = (jornadaResp && jornadaResp.datos) ? jornadaResp.datos : jornadaResp;
        const ids = ((jornada && Array.isArray(jornada.cuestionarioIds)) ? jornada.cuestionarioIds : [])
            .filter(id => id != null);
        const detalles = [];
        for (const id of ids) {
            if (seq !== busquedaCuestionariosSeq) return;
            try { detalles.push(await apiManager.get(`/api/cuestionarios/${id}`)); } catch {}
        }
        cuestionarios = detalles;
    } catch (e) {
        try {
            cuestionarios = await apiManager.get('/api/cuestionarios/para-asignar?estado=aprobado');
        } catch (_) {
            cuestionarios = await apiManager.get('/api/cuestionarios/para-asignar');
        }
    }
} else {
    try {
        cuestionarios = await apiManager.get('/api/cuestionarios/para-asignar?estado=aprobado');
    } catch (_) {
        cuestionarios = await apiManager.get('/api/cuestionarios/para-asignar');
    }
}

if (!jornadaFiltroSeleccion) {
    cuestionarios = cuestionarios.filter(c => c.estado && c.estado.toLowerCase() === 'aprobado');
}

if (seq !== busquedaCuestionariosSeq) return;

if (filtro) {
    cuestionarios = cuestionarios.filter(c => coincideBusquedaIdOTexto(c, filtro));
}

const total = cuestionarios.length;
const totalPag = Math.max(1, Math.ceil(total / modalCuestPorPagina));
modalCuestPagina = Math.min(modalCuestPagina, totalPag);
const start = (modalCuestPagina - 1) * modalCuestPorPagina;
const pageItems = cuestionarios.slice(start, start + modalCuestPorPagina);

const tbody = document.getElementById('tabla-selector-cuestionario');
tbody.innerHTML = '';
const colspan = modoOtras ? 7 : 6;

if (!pageItems.length) {
tbody.innerHTML = `<tr><td colspan="${colspan}" class="text-center">${modoOtras ? 'No hay cuestionarios en otras jornadas de la misma semana' : 'No hay cuestionarios disponibles'}</td></tr>`;
} else {
pageItems.forEach(c => {
const tr = document.createElement('tr');
const resumenId = `resumen-cuestionario-${c.id}`;
const jornadaCelda = modoOtras
    ? `<td>${c.jornadaNombre || c.jornadaId || ''}</td>`
    : '';
tr.innerHTML = `
               <td><strong>${c.id}</strong></td>
               <td>${c.tematica || 'Sin temática'}</td>
               <td><span class="badge ${Utils.getEstadoBadgeClass(c.estado, 'cuestionario')}">${Utils.formatearEstadoCuestionario(c.estado)}</span></td>
               <td>${c.fechaCreacion ? formatFechaFlexible(c.fechaCreacion) : ''}</td>
               <td><em id="${resumenId}">Cargando…</em></td>
               ${jornadaCelda}
               <td class="selector-accion"><button type="button" class="btn btn-sm btn-success" onclick="seleccionarCuestionarioModal(${c.id})">Seleccionar</button></td>
           `;
tbody.appendChild(tr);

const pintarResumen = (items) => {
    const textos = resumenTextosPreguntas(items);
    const el = document.getElementById(resumenId);
    if (el) el.innerHTML = textos.length ? textos.join('<br>') : '<em>Sin preguntas</em>';
};
if (Array.isArray(c.preguntas) && c.preguntas.length) {
    pintarResumen(c.preguntas);
} else {
    setTimeout(async () => {
        try {
            const det = await apiManager.get(`/api/cuestionarios/${c.id}`);
            pintarResumen(Array.isArray(det?.preguntas) ? det.preguntas : []);
        } catch (e) {
            const el = document.getElementById(resumenId);
            if (el) el.innerHTML = '<em>Error al cargar</em>';
        }
    }, 0);
}
});
}

let pagEl = document.getElementById('paginacion-selector-cuestionario');
if (!pagEl) {
    pagEl = document.createElement('nav');
    pagEl.id = 'paginacion-selector-cuestionario';
    pagEl.className = 'mt-2';
    tbody.parentElement.parentElement.appendChild(pagEl);
}
pagEl.innerHTML = '';
if (totalPag > 1) {
    const ul = document.createElement('ul');
    ul.className = 'pagination pagination-sm mb-0';
    const prev = document.createElement('li');
    prev.className = `page-item ${modalCuestPagina === 1 ? 'disabled' : ''}`;
    prev.innerHTML = `<a class="page-link" href="#" onclick="modalCuestPagina=Math.max(1, modalCuestPagina-1); buscarCuestionariosModal(); return false;">Anterior</a>`;
    ul.appendChild(prev);
    const inicio = Math.max(1, modalCuestPagina - 2);
    const fin = Math.min(totalPag, modalCuestPagina + 2);
    for (let i = inicio; i <= fin; i++) {
        const li = document.createElement('li');
        li.className = `page-item ${i === modalCuestPagina ? 'active' : ''}`;
        li.innerHTML = `<a class="page-link" href="#" onclick="modalCuestPagina=${i}; buscarCuestionariosModal(); return false;">${i}</a>`;
        ul.appendChild(li);
    }
    const next = document.createElement('li');
    next.className = `page-item ${modalCuestPagina === totalPag ? 'disabled' : ''}`;
    next.innerHTML = `<a class="page-link" href="#" onclick="modalCuestPagina=Math.min(${totalPag}, modalCuestPagina+1); buscarCuestionariosModal(); return false;">Siguiente</a>`;
    ul.appendChild(next);
    pagEl.appendChild(ul);
}
} catch (e) {
if (seq !== busquedaCuestionariosSeq) return;
mostrarError('Error al buscar cuestionarios: ' + e.message);
}
}


// Funciones para asignar desde la tabla
let concursanteParaAsignar = null;
let comboRecicladoPendienteId = null;
let jornadaReciclajePendienteId = null;

async function cancelarReciclajePendiente() {
    if (!comboRecicladoPendienteId || !jornadaReciclajePendienteId) return;
    const comboHijoId = comboRecicladoPendienteId;
    const jornadaId = jornadaReciclajePendienteId;
    try {
        await apiManager.deleteUndoable(`/api/jornadas/${jornadaId}/reciclaje-combo/${comboHijoId}`, {
            label: `Cancelar reciclaje combo ${comboHijoId}`
        });
    } finally {
        comboRecicladoPendienteId = null;
        jornadaReciclajePendienteId = null;
    }
}

function registrarUndoReciclajeParcialConAsignacion({ jornadaId, comboPadreId, preguntaUsadaId, comboHijoId, concursanteId, comboAnteriorId }) {
    let opId = apiManager.ultimaOperacionUndoId;
    if (!window.UndoManager || !opId) return false;
    let hijoActual = comboHijoId;
    window.UndoManager.record(accionUndoConcursante(concursanteId, {
        label: `Reciclaje parcial combo ${comboPadreId}`,
        undo: async () => {
            if (concursanteId) {
                const actual = await apiManager.get(`/api/concursantes/${concursanteId}`);
                await apiManager.put(`/api/concursantes/${concursanteId}`, { ...actual, comboId: comboAnteriorId || null });
            }
            await apiManager.post(`/api/undo/${opId}`, {});
        },
        do: async () => {
            const r = await apiManager.post(`/api/jornadas/${jornadaId}/reciclar-combo-parcial/${comboPadreId}`, { preguntaUsadaId });
            if (apiManager.ultimaOperacionUndoId) opId = apiManager.ultimaOperacionUndoId;
            hijoActual = r?.datos?.comboHijoId || hijoActual;
            if (concursanteId && hijoActual) {
                const actual = await apiManager.get(`/api/concursantes/${concursanteId}`);
                await apiManager.put(`/api/concursantes/${concursanteId}`, { ...actual, comboId: hijoActual });
            }
        }
    }));
    return true;
}

function abrirSelectorCuestionarioParaConcursante(concursanteId, modoOtras = false) {
const c = concursantes.find(x => x && x.id === concursanteId);
if (!exigirPermisoEdicionConcursante(c)) return;
const jornadaId = exigirJornadaParaBusqueda(c && c.jornadaId, 'un cuestionario');
if (!jornadaId) return;
concursanteParaAsignar = concursanteId;
modalCuestPagina = 1;
jornadaFiltroSeleccion = jornadaId;
selectorModoOtrasJornadas = !!modoOtras;
actualizarUiSelectorOtras('cuestionario');
buscarCuestionariosModal();
mostrarSelectorEncima(document.getElementById('modal-selector-cuestionario')).show();
}

function abrirSelectorComboParaConcursante(concursanteId, modoOtras = false) {
const c = concursantes.find(x => x && x.id === concursanteId);
if (!exigirPermisoEdicionConcursante(c)) return;
const jornadaId = exigirJornadaParaBusqueda(c && c.jornadaId, 'un combo');
if (!jornadaId) return;
concursanteParaAsignar = concursanteId;
modalComboPagina = 1;
jornadaFiltroSeleccion = jornadaId;
selectorModoOtrasJornadas = !!modoOtras;
actualizarUiSelectorOtras('combo');
buscarCombosModal();
mostrarSelectorEncima(document.getElementById('modal-selector-combo')).show();
}

async function seleccionarCuestionarioModal(id) {
const esArrastre = selectorModoOtrasJornadas;
const jornadaDestino = jornadaFiltroSeleccion;
if (concursanteParaAsignar) {
try {
const paginaAntes = paginaActual;
await registrarUndoPutConcursante(
    concursanteParaAsignar,
    (prev) => ({ ...prev, cuestionarioId: id }),
    `Asignar cuestionario ${id} a concursante ${concursanteParaAsignar}`,
    paginaAntes,
    esArrastre ? {
        alHacer: () => anexarNotaArrastre('cuestionario', id, jornadaDestino),
        alDeshacer: () => quitarNotaArrastre('cuestionario', id, jornadaDestino)
    } : {}
);
mostrarExito('Cuestionario asignado correctamente');
} catch (error) {
mostrarError('Error al asignar cuestionario: ' + error.message);
}
concursanteParaAsignar = null;
concursanteParaReemplazo = null;
} else {
// Asignar al formulario: la nota se anota al guardar el concursante
document.getElementById('cuestionario-id').value = id;
actualizarBotonVerCuestionario();
actualizarRestriccionJornadaEnFormulario();
if (esArrastre) {
    dejarArrastrePendiente('cuestionario', id, jornadaDestino);
} else {
    olvidarArrastrePendiente('cuestionario');
}
}
const modal = bootstrap.Modal.getInstance(document.getElementById('modal-selector-cuestionario'));
modal.hide();
}

async function seleccionarComboModal(id) {
const esArrastre = selectorModoOtrasJornadas;
const jornadaDestino = jornadaFiltroSeleccion;
if (concursanteParaAsignar) {
try {
const paginaAntes = paginaActual;
await registrarUndoPutConcursante(
    concursanteParaAsignar,
    (prev) => ({ ...prev, comboId: id }),
    `Asignar combo ${id} a concursante ${concursanteParaAsignar}`,
    paginaAntes,
    esArrastre ? {
        alHacer: () => anexarNotaArrastre('combo', id, jornadaDestino),
        alDeshacer: () => quitarNotaArrastre('combo', id, jornadaDestino)
    } : {}
);
mostrarExito('Combo asignado correctamente');
} catch (error) {
mostrarError('Error al asignar combo: ' + error.message);
}
concursanteParaAsignar = null;
concursanteParaReemplazo = null;
} else {
// Asignar al formulario (nuevo concursante o edición sin guardar aún)
    if (comboRecicladoPendienteId && String(comboRecicladoPendienteId) !== String(id)) {
        await cancelarReciclajePendiente();
    }
    actualizarComboEnFormulario(id);
    actualizarRestriccionJornadaEnFormulario();
    if (esArrastre) {
        dejarArrastrePendiente('combo', id, jornadaDestino);
    } else {
        olvidarArrastrePendiente('combo');
    }
}
const modal = bootstrap.Modal.getInstance(document.getElementById('modal-selector-combo'));
modal.hide();
}

function limpiarSelectorCuestionario() {
document.getElementById('cuestionario-id').value = '';
olvidarArrastrePendiente('cuestionario');
actualizarBotonVerCuestionario();
actualizarRestriccionJornadaEnFormulario();
}

async function desasignarCuestionarioModal() {
    if (!concursanteParaAsignar) return;
    try {
        const paginaAntes = paginaActual;
        await desasignarCuestionarioConcursante(concursanteParaAsignar, paginaAntes);
        mostrarExito('Cuestionario desasignado correctamente');
    } catch (error) {
        mostrarError('Error al desasignar cuestionario: ' + error.message);
    }
    concursanteParaAsignar = null;
    concursanteParaReemplazo = null;
    const modal = bootstrap.Modal.getInstance(document.getElementById('modal-selector-cuestionario'));
    if (modal) modal.hide();
}

async function desasignarComboModal() {
    if (!concursanteParaAsignar) return;
    try {
        const paginaAntes = paginaActual;
        await desasignarComboConcursante(concursanteParaAsignar, paginaAntes);
        mostrarExito('Combo desasignado correctamente');
    } catch (error) {
        mostrarError('Error al desasignar combo: ' + error.message);
    }
    concursanteParaAsignar = null;
    concursanteParaReemplazo = null;
    const modal = bootstrap.Modal.getInstance(document.getElementById('modal-selector-combo'));
    if (modal) modal.hide();
}

async function desasignarCuestionarioDesdePreview() {
    if (!concursanteParaReemplazo) return;
    try {
        const paginaAntes = paginaActual;
        await desasignarCuestionarioConcursante(concursanteParaReemplazo, paginaAntes);
        mostrarExito('Cuestionario desasignado correctamente');
        const modal = bootstrap.Modal.getInstance(document.getElementById('modal-preview-cuestionario'));
        if (modal) modal.hide();
        concursanteParaReemplazo = null;
    } catch (error) {
        mostrarError('Error al desasignar cuestionario: ' + error.message);
    }
}

async function desasignarComboDesdePreview() {
    if (!concursanteParaReemplazo) return;
    try {
        const paginaAntes = paginaActual;
        await desasignarComboConcursante(concursanteParaReemplazo, paginaAntes);
        mostrarExito('Combo desasignado correctamente');
        const modal = bootstrap.Modal.getInstance(document.getElementById('modal-preview-combo'));
        if (modal) modal.hide();
        concursanteParaReemplazo = null;
    } catch (error) {
        mostrarError('Error al desasignar combo: ' + error.message);
    }
}

// Funciones para selector de combos
function abrirSelectorCombo(modoOtras = false) {
concursanteParaAsignar = null;
const jornadaId = exigirJornadaParaBusqueda(jornadaIdDelFormulario(), 'un combo');
if (!jornadaId) return;
jornadaFiltroSeleccion = jornadaId;
selectorModoOtrasJornadas = !!modoOtras;
modalComboPagina = 1;
actualizarUiSelectorOtras('combo');
buscarCombosModal();
mostrarSelectorEncima(document.getElementById('modal-selector-combo')).show();
}

function abrirSelectorComboOtras() {
    abrirSelectorCombo(true);
}

async function buscarCombosModal() {
const seq = ++busquedaCombosSeq;
const modoOtras = !!selectorModoOtrasJornadas;
const filtro = (document.getElementById('buscador-combo')?.value || '').trim().toLowerCase();
const tbodyInicio = document.getElementById('tabla-selector-combo');
if (tbodyInicio) {
    tbodyInicio.innerHTML = `<tr><td colspan="${modoOtras ? 7 : 6}" class="text-center">${modoOtras ? 'Buscando en otras jornadas de la misma semana (lunes–domingo)…' : 'Buscando…'}</td></tr>`;
}

try {
let combos = [];
if (jornadaFiltroSeleccion && modoOtras) {
    const resp = await apiManager.get(`/api/jornadas/${jornadaFiltroSeleccion}/contenido-otras?tipo=combos`);
    combos = unwrapListaApi(resp);
} else if (jornadaFiltroSeleccion) {
    try {
        const jornadaResp = await apiManager.get(`/api/jornadas/${jornadaFiltroSeleccion}`);
        const jornada = (jornadaResp && jornadaResp.datos) ? jornadaResp.datos : jornadaResp;
        const ids = ((jornada && Array.isArray(jornada.comboIds)) ? jornada.comboIds : [])
            .filter(id => id != null);
        const detalles = [];
        for (const id of ids) {
            if (seq !== busquedaCombosSeq) return;
            try { detalles.push(await apiManager.get(`/api/combos/${id}`)); } catch {}
        }
        combos = detalles;
    } catch (e) {
        try {
            combos = await apiManager.get('/api/combos/para-asignar?estado=aprobado');
        } catch (_) {
            combos = await apiManager.get('/api/combos/para-asignar');
        }
    }
} else {
    try {
        combos = await apiManager.get('/api/combos/para-asignar?estado=aprobado');
    } catch (_) {
        combos = await apiManager.get('/api/combos/para-asignar');
    }
}

if (seq !== busquedaCombosSeq) return;

if (!jornadaFiltroSeleccion) {
    combos = combos.filter(c => c.estado && c.estado.toLowerCase() === 'aprobado');
}

if (filtro) {
    combos = combos.filter(c => coincideBusquedaIdOTexto(c, filtro));
}

const total = combos.length;
const totalPag = Math.max(1, Math.ceil(total / modalComboPorPagina));
modalComboPagina = Math.min(modalComboPagina, totalPag);
const start = (modalComboPagina - 1) * modalComboPorPagina;
const pageItems = combos.slice(start, start + modalComboPorPagina);

const tbody = document.getElementById('tabla-selector-combo');
tbody.innerHTML = '';
const colspan = modoOtras ? 7 : 6;

if (!pageItems.length) {
tbody.innerHTML = `<tr><td colspan="${colspan}" class="text-center">No hay combos disponibles</td></tr>`;
} else {
pageItems.forEach(c => {
const comboId = c.id ?? c.datos?.id;
if (!comboId) return;
const tr = document.createElement('tr');
const resumenId = `resumen-combo-${comboId}`;
const jornadaCelda = modoOtras
    ? `<td>${c.jornadaNombre || c.jornadaId || ''}</td>`
    : '';
tr.innerHTML = `
               <td><strong>${comboId}</strong></td>
               <td>${c.tematica || 'Sin temática'}</td>
               <td><span class="badge ${Utils.getEstadoBadgeClass(c.estado, 'combo')}">${Utils.formatearEstadoCombo(c.estado)}</span></td>
               <td>${c.fechaCreacion ? formatFechaFlexible(c.fechaCreacion) : ''}</td>
               <td><em id="${resumenId}">Cargando…</em></td>
               ${jornadaCelda}
               <td class="selector-accion">
                   <button type="button" class="btn btn-sm btn-success" onclick="seleccionarComboModal(${comboId})">Seleccionar</button>
               </td>
           `;
tbody.appendChild(tr);

const pintarResumen = (items) => {
    const textos = (items || []).filter(it => it && it.pregunta).slice(0, 3).map(it => {
        const q = (typeof it.pregunta === 'object' && it.pregunta) ? it.pregunta : it;
        const texto = q?.pregunta || '';
        const factor = it.factorMultiplicacion || it.factor || '';
        const fx = factor ? `<span class="badge bg-warning">${factor}</span> ` : '';
        return `${fx}${texto}`.trim();
    }).filter(Boolean);
    const el = document.getElementById(resumenId);
    if (el) el.innerHTML = textos.length ? textos.join('<br>') : '<em>Sin preguntas</em>';
};
if (Array.isArray(c.preguntas) && c.preguntas.length) {
    pintarResumen(c.preguntas);
} else {
    setTimeout(async () => {
        try {
            const det = await apiManager.get(`/api/combos/${comboId}`);
            pintarResumen(Array.isArray(det?.preguntas) ? det.preguntas : []);
        } catch (e) {
            const el = document.getElementById(resumenId);
            if (el) el.innerHTML = '<em>Error al cargar</em>';
        }
    }, 0);
}
});
}

let pagEl = document.getElementById('paginacion-selector-combo');
if (!pagEl) {
    pagEl = document.createElement('nav');
    pagEl.id = 'paginacion-selector-combo';
    pagEl.className = 'mt-2';
    tbody.parentElement.parentElement.appendChild(pagEl);
}
pagEl.innerHTML = '';
if (totalPag > 1) {
    const ul = document.createElement('ul');
    ul.className = 'pagination pagination-sm mb-0';
    const prev = document.createElement('li');
    prev.className = `page-item ${modalComboPagina === 1 ? 'disabled' : ''}`;
    prev.innerHTML = `<a class="page-link" href="#" onclick="modalComboPagina=Math.max(1, modalComboPagina-1); buscarCombosModal(); return false;">Anterior</a>`;
    ul.appendChild(prev);
    const inicio = Math.max(1, modalComboPagina - 2);
    const fin = Math.min(totalPag, modalComboPagina + 2);
    for (let i = inicio; i <= fin; i++) {
        const li = document.createElement('li');
        li.className = `page-item ${i === modalComboPagina ? 'active' : ''}`;
        li.innerHTML = `<a class="page-link" href="#" onclick="modalComboPagina=${i}; buscarCombosModal(); return false;">${i}</a>`;
        ul.appendChild(li);
    }
    const next = document.createElement('li');
    next.className = `page-item ${modalComboPagina === totalPag ? 'disabled' : ''}`;
    next.innerHTML = `<a class="page-link" href="#" onclick="modalComboPagina=Math.min(${totalPag}, modalComboPagina+1); buscarCombosModal(); return false;">Siguiente</a>`;
    ul.appendChild(next);
    pagEl.appendChild(ul);
}
} catch (error) {
if (seq !== busquedaCombosSeq) return;
mostrarError('Error al cargar combos: ' + error.message);
}
}

async function limpiarSelectorCombo() {
if (comboRecicladoPendienteId) {
    await cancelarReciclajePendiente();
}
document.getElementById('combo-id').value = '';
document.getElementById('combo-id').dataset.comboId = '';
olvidarArrastrePendiente('combo');
actualizarBotonVerCombo();
actualizarBotonReciclarCombo(null);
actualizarRestriccionJornadaEnFormulario();
}

// Función para iniciar reciclaje de combo ya seleccionado en el formulario
async function iniciarReciclajeComboDesdeFormulario(comboIdOverride) {
    const comboId = comboIdOverride
        || document.getElementById('combo-id')?.dataset?.comboId
        || document.getElementById('combo-id')?.value?.replace(/[^0-9]/g, '')
        || '';
    
    if (!comboId) {
        mostrarError('No hay un combo seleccionado');
        return;
    }
    if (await comboEstaReciclado(comboId)) {
        mostrarError('Este combo ya ha sido reciclado');
        actualizarBotonReciclarCombo(comboId);
        return;
    }
    
    const jornadaId = obtenerJornadaIdParaReciclaje();
    if (!jornadaId) {
        mostrarError('Debe seleccionar una jornada antes de reciclar el combo');
        return;
    }
    
    try {
        // Cargar preguntas del combo
        const response = await apiManager.get(`/api/combos/${comboId}/preguntas`);
        
        if (!response || !response.exito || !Array.isArray(response.datos)) {
            mostrarError('No se pudieron cargar las preguntas del combo');
            return;
        }
        
        const preguntas = response.datos;
        
        if (!validarComboReciclable(preguntas)) {
            return;
        }
        
        mostrarModalReciclajeCombo(comboId, Utils.ordenarPreguntasPorMultiplicador(preguntas), jornadaId);
        
    } catch (error) {
        console.error('Error al cargar preguntas del combo:', error);
        mostrarError('Error al cargar preguntas del combo: ' + error.message);
    }
}

// Función para mostrar modal de reciclaje de combo
function mostrarModalReciclajeCombo(comboId, preguntas, jornadaId) {
    const textoRestantes = 'Se creará un nuevo combo con las 2 preguntas restantes.';
    preguntas = Utils.ordenarPreguntasPorMultiplicador(preguntas);

    // Eliminar modal anterior si existe
    const modalAnterior = document.getElementById('modal-reciclar-combo-formulario');
    if (modalAnterior) {
        modalAnterior.remove();
    }
    
    // Crear modal
    const modalHtml = `
        <div class="modal fade" id="modal-reciclar-combo-formulario" tabindex="-1">
            <div class="modal-dialog">
                <div class="modal-content">
                    <div class="modal-header">
                        <h5 class="modal-title">
                            <i class="fas fa-recycle"></i> Reciclar Combo #${comboId}
                        </h5>
                        <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
                    </div>
                    <div class="modal-body">
                        <div class="alert alert-info">
                            <i class="fas fa-info-circle"></i>
                            <strong>Selecciona la pregunta que se usó en este combo:</strong><br>
                            ${textoRestantes}
                        </div>
                        <div id="preguntas-combo-reciclar" class="row">
                            ${preguntas.map((p, i) => {
                                const preguntaId = p.id || p.pregunta?.id;
                                const preguntaTexto = (typeof p.pregunta === 'string' ? p.pregunta : p.pregunta?.pregunta) || 'Sin texto';
                                const respuesta = p.respuesta || p.pregunta?.respuesta || '';
                                const factorTxt = Utils.formatearMultiplicador(Utils.extraerFactorPreguntaCombo(p));
                                return `
                                    <div class="col-md-12 mb-3">
                                        <div class="form-check">
                                            <input class="form-check-input" type="radio" name="preguntaUsadaReciclar" id="pregUsada${preguntaId}" value="${preguntaId}">
                                            <label class="form-check-label" for="pregUsada${preguntaId}">
                                                <strong>${factorTxt || `Pregunta ${i + 1}`}:</strong> ${preguntaTexto.substring(0, 100)}${preguntaTexto.length > 100 ? '...' : ''}
                                                ${respuesta ? `<br><small class="text-muted">Respuesta: ${respuesta}</small>` : ''}
                                            </label>
                                        </div>
                                    </div>
                                `;
                            }).join('')}
                        </div>
                    </div>
                    <div class="modal-footer">
                        <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Cancelar</button>
                        <button type="button" class="btn btn-warning" id="btn-confirmar-reciclaje-formulario" onclick="confirmarReciclajeComboDesdeFormulario('${comboId}', '${jornadaId}')">
                            <i class="fas fa-check"></i> Confirmar Reciclaje
                        </button>
                    </div>
                </div>
            </div>
        </div>
    `;
    
    // Insertar modal en el body
    document.body.insertAdjacentHTML('beforeend', modalHtml);
    
    // Mostrar modal
    const modal = new bootstrap.Modal(document.getElementById('modal-reciclar-combo-formulario'));
    modal.show();
    
    // Limpiar al cerrar
    document.getElementById('modal-reciclar-combo-formulario').addEventListener('hidden.bs.modal', function() {
        this.remove();
    });
}

// Función para confirmar reciclaje de combo desde formulario
async function confirmarReciclajeComboDesdeFormulario(comboId, jornadaId) {
    const preguntaSeleccionada = document.querySelector('input[name="preguntaUsadaReciclar"]:checked');
    let comboHijoId = null;
    
    if (!preguntaSeleccionada) {
        mostrarError('Debe seleccionar una pregunta usada');
        return;
    }
    
    const preguntaUsadaId = preguntaSeleccionada.value;
    
    try {
        // Obtener usuario actual
        const usuario = JSON.parse(localStorage.getItem('usuario') || '{}');
        const usuarioId = usuario.id;
        
        if (!usuarioId) {
            mostrarError('No se pudo identificar al usuario');
            return;
        }
        
        // Llamar al endpoint de reciclaje parcial
        const response = await apiManager.post(`/api/jornadas/${jornadaId}/reciclar-combo-parcial/${comboId}`, {
            preguntaUsadaId: preguntaUsadaId
        });
        
        comboHijoId = response?.datos?.comboHijoId;
        if (response && response.exito && comboHijoId) {
            const modal = bootstrap.Modal.getInstance(document.getElementById('modal-reciclar-combo-formulario'));
            if (modal) modal.hide();

            await conAnclaUndoConcursante(concursanteActual?.id, () => apiManager.registrarUndoBackend({
                label: `Reciclaje parcial combo ${comboId}`,
                redo: async () => {
                    await apiManager.post(`/api/jornadas/${jornadaId}/reciclar-combo-parcial/${comboId}`, {
                        preguntaUsadaId: preguntaUsadaId
                    });
                }
            }));
            if (concursanteActual?.id) {
                await pintarConcursanteGuardado(concursanteActual.id, false);
            }
            if (concursanteActual && String(concursanteActual.comboId) === String(comboId)) {
                concursanteActual.comboReciclado = true;
            }
            await actualizarBotonReciclarCombo(comboId);
            mostrarExito(`Combo reciclado. Se creó el combo #${comboHijoId}. Se mantiene el combo original.`);
        } else {
            mostrarError(response?.mensaje || 'Error al reciclar el combo');
        }
    } catch (error) {
        console.error('Error al reciclar combo:', error);
        if (comboHijoId) {
            try {
                await apiManager.delete(`/api/jornadas/${jornadaId}/reciclaje-combo/${comboHijoId}`);
            } catch (cancelError) {
                console.error('Error al limpiar combo reciclado:', cancelError);
            }
        }
        mostrarError('Error al reciclar el combo: ' + (error.message || error));
    }
}

// --- ORDENACIÓN POR COLUMNA con indicadores ---
function actualizarIndicadoresOrdenamientoConcursantes() {
    const tabla = document.getElementById('tabla-concursantes-header');
    if (!tabla) return;
    const headers = tabla.querySelectorAll('thead th');
    headers.forEach((th, idx) => {
        const indicator = th.querySelector('.sort-indicator');
        if (!indicator) return;
        indicator.className = 'sort-indicator inactive';
        if (tabla.dataset.ordenCol == idx) {
            const isAsc = tabla.dataset.ordenAsc === 'true';
            indicator.className = `sort-indicator active ${isAsc ? 'asc' : 'desc'}`;
        }
    });
}

function ordenarTablaConcursantes(colIndex, tipo = 'string') {
const tabla = document.getElementById('tabla-concursantes-header');
if (!tabla) return;
const asc = tabla.dataset.ordenCol == colIndex ? tabla.dataset.ordenAsc !== 'true' : true;

// Mapear índice a sortBy del backend (encabezados en la tabla de cabecera)
const headerMap = Array.from(tabla.querySelectorAll('thead th')).map(th => th.textContent.trim());
const header = headerMap[colIndex] || '';
const mapSortBy = {
    'ID': 'id',
    'JORNADA': 'jornadaNombre',
    'DÍA GRABACIÓN': 'diaGrabacion',
    'LUGAR': 'lugar',
    'NOMBRE': 'nombre',
    'EDAD': 'edad',
    'OCUPACIÓN': 'ocupacion',
    'RR SS': 'redesSociales',
    'CUEST': 'cuestionarioId',
    'COMBO': 'comboId',
    'X': 'factorX',
    'RESULTADO': 'resultado',
    'NOTAS GRABACIÓN': 'notasGrabacion',
    'GUIONISTA': 'guionista',
    'VALORACIÓN GUIONISTA': 'valoracionGuionista',
    'ESTADO': 'estado',
    'MOMENTOS DESTACADOS': 'momentosDestacados',
    'DURACIÓN': 'duracion',
    'DUR. DIRECCIÓN': 'duracionDireccion',
    'DUR. FINAL': 'duracionFinal',
    'VALORACIÓN FINAL': 'valoracionFinal',
    'Nº PGM': 'numeroPrograma',
    'ORDEN ESCALETA': 'ordenEscaleta',
    'BONICO': 'bonico'
};

sortByConcursantes = mapSortBy[header] || 'id';
sortAscConcursantes = asc;

// Guardar estado visual
tabla.dataset.ordenCol = colIndex;
tabla.dataset.ordenAsc = asc;
actualizarIndicadoresOrdenamientoConcursantes();

// Recargar desde servidor con nuevo sort
paginaActual = 0;
cargarConcursantes(true);
}

// Añadir listeners a los th (cabecera está en tabla-concursantes-header)
setTimeout(() => {
const tabla = document.getElementById('tabla-concursantes-header');
if (tabla) {
if (tabla.dataset.ordenCol == null || tabla.dataset.ordenCol === '') {
    tabla.dataset.ordenCol = '0';
    tabla.dataset.ordenAsc = String(sortAscConcursantes);
}
tabla.querySelectorAll('thead th').forEach((th, idx) => {
th.style.cursor = 'pointer';
th.onclick = (e) => {
    // Evitar conflicto si se está redimensionando
    if (typeof isTableResizing === 'function' && isTableResizing('tabla-concursantes-header')) return;
    ordenarTablaConcursantes(idx, th.dataset.tipo || 'string');
};
});
actualizarIndicadoresOrdenamientoConcursantes();
}
}, 500);

// --- AUTO-SCROLL HORIZONTAL EN TABLA DE CONCURSANTES ---
function inicializarScrollbarPersonalizadaConcursantes() {
    const container = document.getElementById('tabla-concursantes-body-wrapper');
    const scrollbar = document.getElementById('scrollbar-concursantes');
    const thumb = document.getElementById('thumb-concursantes');
    if (!container || !scrollbar || !thumb) return;

    function actualizarThumb() {
        const scrollWidth = container.scrollWidth;
        const clientWidth = container.clientWidth;
        const maxScrollLeft = Math.max(1, scrollWidth - clientWidth);
        const scrollLeft = container.scrollLeft;
        const thumbWidthPx = Math.max(20, (clientWidth / Math.max(scrollWidth, 1)) * scrollbar.clientWidth);
        const maxThumbLeft = Math.max(0, scrollbar.clientWidth - thumbWidthPx);
        const thumbLeft = (scrollLeft / maxScrollLeft) * maxThumbLeft;
        thumb.style.width = `${thumbWidthPx}px`;
        thumb.style.left = `${thumbLeft}px`;
    }

    function verificarVisibilidad() {
        const rect = container.getBoundingClientRect();
        const isVisible = rect.top < window.innerHeight && rect.bottom > 0;
        scrollbar.style.display = isVisible ? 'block' : 'none';
        if (isVisible) {
            actualizarThumb();
        }
    }

    container.addEventListener('scroll', actualizarThumb);
    window.addEventListener('resize', actualizarThumb);
    window.addEventListener('scroll', verificarVisibilidad);

    // Drag del thumb
    let dragging = false;
    let startX = 0;
    let startLeft = 0;
    thumb.addEventListener('mousedown', function(e) {
        dragging = true;
        startX = e.clientX;
        startLeft = Number.parseFloat(thumb.style.left || '0');
        e.preventDefault();
    });
    document.addEventListener('mousemove', function(e) {
        if (!dragging) return;
        const delta = e.clientX - startX;
        const newLeft = startLeft + delta;
        const maxLeft = Math.max(0, scrollbar.clientWidth - thumb.clientWidth);
        const clampedLeft = Math.max(0, Math.min(newLeft, maxLeft));
        thumb.style.left = `${clampedLeft}px`;

        const maxScrollLeft = Math.max(0, container.scrollWidth - container.clientWidth);
        container.scrollLeft = maxLeft > 0 ? (clampedLeft / maxLeft) * maxScrollLeft : 0;
    });
    document.addEventListener('mouseup', function() { dragging = false; });

    // Click en track
    scrollbar.addEventListener('click', function(e) {
        if (e.target === thumb) return;
        const rect = scrollbar.getBoundingClientRect();
        const clickX = e.clientX - rect.left;
        const targetLeft = clickX - (thumb.clientWidth / 2);
        const maxLeft = Math.max(0, scrollbar.clientWidth - thumb.clientWidth);
        const clampedLeft = Math.max(0, Math.min(targetLeft, maxLeft));
        thumb.style.left = `${clampedLeft}px`;

        const maxScrollLeft = Math.max(0, container.scrollWidth - container.clientWidth);
        container.scrollLeft = maxLeft > 0 ? (clampedLeft / maxLeft) * maxScrollLeft : 0;
    });

    document.body.style.paddingBottom = '16px';
    verificarVisibilidad();
    actualizarThumb();
}

function inicializarCabeceraFlotanteConcursantes() {
    const container = document.getElementById('tabla-concursantes-body-wrapper');
    const table = document.getElementById('tabla-concursantes-header');
    const thead = table ? table.querySelector('thead') : null;
    const floating = document.getElementById('tabla-concursantes-header-floating');
    if (!container || !table || !thead || !floating) return;

    const debugCabecera = (...args) => console.debug('[CABECERA CONCURSANTES]', ...args);

    const cloneTable = document.createElement('table');
    cloneTable.className = table.className;
    const cloneHead = thead.cloneNode(true);
    cloneTable.appendChild(cloneHead);
    floating.innerHTML = '';
    floating.appendChild(cloneTable);

    function getTopOffset() {
        debugCabecera('TopOffset forzado a 0');
        return 0;
    }

    function syncWidthsAndPosition() {
        const originalTh = thead.querySelectorAll('th');
        const cloneTh = cloneHead.querySelectorAll('th');
        if (!originalTh.length || originalTh.length !== cloneTh.length) return;

        const containerRect = container.getBoundingClientRect();
        floating.style.left = `${containerRect.left}px`;
        floating.style.width = `${container.clientWidth}px`;
        floating.style.top = `${getTopOffset()}px`;

        debugCabecera('syncWidthsAndPosition', {
            containerLeft: containerRect.left,
            containerTop: containerRect.top,
            containerWidth: container.clientWidth,
            containerScrollLeft: container.scrollLeft,
            floatingTop: floating.style.top
        });

        originalTh.forEach((th, i) => {
            const width = th.getBoundingClientRect().width;
            cloneTh[i].style.width = `${width}px`;
            cloneTh[i].style.minWidth = `${width}px`;
            cloneTh[i].style.maxWidth = `${width}px`;
        });

        cloneTable.style.width = `${table.scrollWidth}px`;
        cloneTable.style.transform = `translateX(${-container.scrollLeft}px)`;
    }

    function updateVisibility() {
        const tableRect = table.getBoundingClientRect();
        const topOffset = getTopOffset();
        const headHeight = thead.getBoundingClientRect().height || 0;
        const mustShow = tableRect.top < topOffset && tableRect.bottom > (topOffset + headHeight + 4);
        debugCabecera('updateVisibility', {
            tableTop: tableRect.top,
            tableBottom: tableRect.bottom,
            topOffset,
            headHeight,
            mustShow,
            scrollY: window.scrollY
        });
        floating.style.display = mustShow ? 'block' : 'none';
        if (mustShow) syncWidthsAndPosition();
    }

    container.addEventListener('scroll', () => {
        debugCabecera('scroll horizontal contenedor', { scrollLeft: container.scrollLeft });
        syncWidthsAndPosition();
    });
    window.addEventListener('resize', () => {
        debugCabecera('window resize');
        syncWidthsAndPosition();
        updateVisibility();
    });
    window.addEventListener('scroll', () => {
        debugCabecera('window scroll', { scrollY: window.scrollY });
        updateVisibility();
    });

    if (typeof ResizeObserver !== 'undefined') {
        const ro = new ResizeObserver(() => {
            debugCabecera('ResizeObserver disparado');
            syncWidthsAndPosition();
            updateVisibility();
        });
        ro.observe(container);
        ro.observe(table);
        ro.observe(thead);
    }

    syncWidthsAndPosition();
    updateVisibility();
    setTimeout(() => {
        debugCabecera('recalculo diferido 150ms');
        syncWidthsAndPosition();
        updateVisibility();
    }, 150);
    setTimeout(() => {
        debugCabecera('recalculo diferido 600ms');
        syncWidthsAndPosition();
        updateVisibility();
    }, 600);
}

window.cambiarPassword = function() {
document.getElementById('form-cambiar-password').reset();
const modal = new bootstrap.Modal(document.getElementById('modal-cambiar-password'));
modal.show();
};

// Función para formatear fechas al formato DD/MM/YYYY
function formatearFecha(fecha) {
if (!fecha) return '';

try {
let fechaObj;

// Si la fecha viene en formato ISO (YYYY-MM-DD)
if (fecha.includes('-')) {
const partes = fecha.split('-');
if (partes.length === 3) {
const año = parseInt(partes[0]);
const mes = parseInt(partes[1]) - 1; // Los meses en JavaScript van de 0-11
const dia = parseInt(partes[2]);
fechaObj = new Date(año, mes, dia);
} else {
fechaObj = new Date(fecha);
}
} else {
fechaObj = new Date(fecha);
}

// Verificar si la fecha es válida
if (isNaN(fechaObj.getTime())) {
return fecha; // Devolver la fecha original si no se puede parsear
}

const dia = fechaObj.getDate().toString().padStart(2, '0');
const mes = (fechaObj.getMonth() + 1).toString().padStart(2, '0');
const año = fechaObj.getFullYear();

return `${dia}/${mes}/${año}`;
} catch (error) {
console.error('Error al formatear fecha:', fecha, error);
return fecha; // Devolver la fecha original en caso de error
}
}

// Variables para gestión de jornadas
let jornadas = [];
let concursanteParaAsignarJornada = null;

async function cargarJornadas() {
try {
// Cargar solo 5 jornadas más recientes
const response = await apiManager.get('/api/jornadas?page=0&size=5&sortBy=id&sortDir=desc');
let lista = [];
// Normalizar posibles formatos de respuesta
if (Array.isArray(response)) {
    lista = response;
} else if (response && Array.isArray(response.datos)) {
    lista = response.datos;
} else if (response && response.datos && Array.isArray(response.datos.content)) {
    lista = response.datos.content;
} else if (response && Array.isArray(response.content)) {
    lista = response.content;
} else if (response && Array.isArray(response.jornadas)) {
    lista = response.jornadas;
}
if (!Array.isArray(lista)) lista = [];
jornadas = lista;
const sel = document.getElementById('jornada-select');
if (sel) {
    const valorPrevio = sel.value;
    const idsRecientes = new Set(jornadas.map(j => String(j.id)));
    const opcionesExtra = Array.from(sel.options)
        .filter(o => o.value && !idsRecientes.has(String(o.value)))
        .map(o => ({ value: o.value, text: o.textContent }));
    sel.innerHTML = '<option value="">Sin asignar</option>' +
        jornadas.map(j => `<option value="${j.id}">${j.nombre || ('Jornada ' + j.id)}${j.fechaJornada ? ' - ' + new Date(j.fechaJornada).toLocaleDateString('es-ES') : ''}</option>`).join('');
    for (const extra of opcionesExtra) {
        if (!Array.from(sel.options).some(o => String(o.value) === String(extra.value))) {
            const opt = document.createElement('option');
            opt.value = extra.value;
            opt.textContent = extra.text;
            sel.insertBefore(opt, sel.options[1] || null);
        }
    }
    if (valorPrevio) {
        sel.value = valorPrevio;
    }
    actualizarRestriccionJornadaEnFormulario();
}
} catch (error) {
console.error('Error al cargar jornadas:', error);
}
}

// Buscar una jornada concreta por ID y colocarla en el select
async function buscarJornadaPorId() {
    try {
        const input = document.getElementById('jornada-buscar-id');
        const sel = document.getElementById('jornada-select');
        if (!input || !sel) return;
        const id = (input.value || '').trim();
        if (!id) return;
        const j = unwrapJornadaApi(await apiManager.get(`/api/jornadas/${id}`));
        if (!j || !j.id) {
            mostrarError('Jornada no encontrada');
            return;
        }
        const texto = `${j.nombre || ('Jornada ' + j.id)}${j.fechaJornada ? ' - ' + new Date(j.fechaJornada).toLocaleDateString('es-ES') : ''}`;
        const jid = asegurarOpcionJornadaEnSelect(sel, j.id, texto);
        sel.value = jid || '';
        actualizarRestriccionJornadaEnFormulario();
    } catch (e) {
        mostrarError('No se pudo cargar la jornada indicada');
    }
}

function abrirSelectorJornadaParaConcursante(concursanteId) {
const filaJornada = concursantes.find(c => c.id === concursanteId);
if (!exigirPermisoEdicionConcursante(filaJornada)) return;
concursanteParaAsignarJornada = concursanteId;
mostrarModalSelectorJornada();
}

function mostrarModalSelectorJornada() {
const modal = document.getElementById('modal-selector-jornada');
if (!modal) {
crearModalSelectorJornada();
}

cargarJornadas().then(async () => {
const tbody = document.getElementById('tabla-jornadas-selector');
tbody.innerHTML = jornadas.map(jornada => `
           <tr>
               <td>${jornada.nombre}</td>
               <td>${jornada.estado}</td>
               <td>${jornada.fechaJornada ? new Date(jornada.fechaJornada).toLocaleDateString('es-ES') : 'Sin fecha'}</td>
               <td>
                   <button class="btn btn-sm btn-success" onclick="seleccionarJornadaModal(${jornada.id})">
                       <i class="fas fa-check"></i> Seleccionar
                   </button>
               </td>
           </tr>
       `).join('');

const btnDesasignar = document.querySelector('#modal-selector-jornada .btn-danger');
if (btnDesasignar && concursanteParaAsignarJornada) {
    let concursante = (concursantes || []).find(c => c && c.id === concursanteParaAsignarJornada);
    if (!concursante || (concursante.cuestionarioId === undefined && concursante.comboId === undefined)) {
        try {
            concursante = await apiManager.get(`/api/concursantes/${concursanteParaAsignarJornada}`);
        } catch (_) {}
    }
    const bloqueado = concursanteTieneCuestionarioOCombo(concursante);
    btnDesasignar.style.display = bloqueado ? 'none' : '';
    btnDesasignar.disabled = bloqueado;
    btnDesasignar.title = bloqueado ? MENSAJE_NO_DESASIGNAR_JORNADA : '';
}

const modalInstance = new bootstrap.Modal(document.getElementById('modal-selector-jornada'));
modalInstance.show();
});
}

function crearModalSelectorJornada() {
const modalHTML = `
       <div class="modal fade" id="modal-selector-jornada" tabindex="-1">
           <div class="modal-dialog modal-lg">
               <div class="modal-content">
                   <div class="modal-header">
                       <h5 class="modal-title">Seleccionar Jornada</h5>
                       <button type="button" class="btn-close" data-bs-dismiss="modal"></button>
                   </div>
                   <div class="modal-body">
                       <div class="table-responsive">
                           <table class="table table-striped">
                               <thead>
                                   <tr>
                                       <th>Nombre</th>
                                       <th>Estado</th>
                                       <th>Fecha</th>
                                       <th>Acciones</th>
                                   </tr>
                               </thead>
                               <tbody id="tabla-jornadas-selector">
                               </tbody>
                           </table>
                       </div>
                   </div>
                   <div class="modal-footer">
                       <button type="button" class="btn btn-secondary" data-bs-dismiss="modal">Cancelar</button>
                       <button type="button" class="btn btn-danger" onclick="desasignarJornadaModal()">
                           <i class="fas fa-times"></i> Desasignar
                       </button>
                   </div>
               </div>
           </div>
       </div>
   `;
document.body.insertAdjacentHTML('beforeend', modalHTML);
}

async function seleccionarJornadaModal(jornadaId) {
if (concursanteParaAsignarJornada) {
try {
const paginaAntes = paginaActual;
await registrarUndoJornadaConcursante(
    concursanteParaAsignarJornada,
    jornadaId,
    `Asignar jornada ${jornadaId} a concursante ${concursanteParaAsignarJornada}`,
    paginaAntes
);
mostrarExito('Jornada asignada correctamente');
} catch (error) {
mostrarError('Error al asignar jornada: ' + error.message);
}
concursanteParaAsignarJornada = null;
}

const modal = bootstrap.Modal.getInstance(document.getElementById('modal-selector-jornada'));
modal.hide();
}

async function desasignarJornadaModal() {
if (concursanteParaAsignarJornada) {
try {
    let concursante = (concursantes || []).find(c => c && c.id === concursanteParaAsignarJornada);
    if (!concursante) {
        concursante = await apiManager.get(`/api/concursantes/${concursanteParaAsignarJornada}`);
    }
    validarPuedeDesasignarJornada(concursante);
const paginaAntes = paginaActual;
await registrarUndoJornadaConcursante(
    concursanteParaAsignarJornada,
    null,
    `Desasignar jornada de concursante ${concursanteParaAsignarJornada}`,
    paginaAntes
);
mostrarExito('Jornada desasignada correctamente');
} catch (error) {
mostrarError('Error al desasignar jornada: ' + error.message);
}
concursanteParaAsignarJornada = null;
}

const modal = bootstrap.Modal.getInstance(document.getElementById('modal-selector-jornada'));
modal.hide();
}

// Funciones para manejo de fotos
function abrirExploradorFoto(concursanteId, event) {
const filaFoto = concursantes.find(c => c.id === concursanteId);
if (!exigirPermisoEdicionConcursante(filaFoto)) return;
// Detener la propagación del evento para evitar que se active el click del row
if (event) {
event.stopPropagation();
event.preventDefault();
}

// Crear input file dinámicamente
const inputFile = document.createElement('input');
inputFile.type = 'file';
inputFile.accept = 'image/*';
inputFile.style.display = 'none';

inputFile.onchange = function(event) {
const file = event.target.files[0];
if (file) {
subirFotoConcursante(concursanteId, file);
}
// Limpiar el input después de usar
document.body.removeChild(inputFile);
};

// Añadir al DOM y hacer click
document.body.appendChild(inputFile);
inputFile.click();
}

async function subirFotoConcursante(concursanteId, file) {
try {
// Mostrar indicador de carga
mostrarExito('Subiendo foto...');

const formData = new FormData();
formData.append('foto', file);
const endpoint = `/api/concursantes/${concursanteId}/foto`;
const resultado = await conAnclaUndoConcursante(concursanteId, () => apiManager.postFormDataUndoable(endpoint, formData, {
    label: `Cambiar foto del concursante ${concursanteId}`,
    redo: async () => {
        const rehacer = new FormData();
        rehacer.append('foto', file);
        await apiManager.postMultipart(endpoint, rehacer);
    }
}));

// Actualizar la vista de la foto en el formulario si estamos editando
if (concursanteActual && concursanteActual.id === concursanteId) {
    // Actualizar la URL de la foto en el preview
    const fotoPreview = document.getElementById('foto-preview-img');
    const fotoPreviewDiv = document.getElementById('foto-preview');
    if (fotoPreview && resultado && resultado.foto) {
        fotoPreview.src = `/uploads/${resultado.foto}`;
        fotoPreviewDiv.style.display = 'block';
    }
}

        await pintarConcursanteGuardado(concursanteId, false);
mostrarExito('Foto subida correctamente');

} catch (error) {
console.error('Error al subir foto:', error);
mostrarError('Error al subir la foto: ' + error.message);
}
}

// Funciones para el formulario de fotos
function limpiarFoto() {
document.getElementById('foto-concursante').value = '';
document.getElementById('foto-nombre').value = '';
document.getElementById('foto-preview').style.display = 'none';
}

// Funciones para configuración de columnas
function mostrarConfiguracionColumnas() {
// Cargar configuración actual en los checkboxes
cargarConfiguracionEnModal();
const modal = new bootstrap.Modal(document.getElementById('modal-config-columnas'));
modal.show();
}

function cargarConfiguracionEnModal() {
Object.keys(MAPEO_COLUMNAS_A_CHECKBOX).forEach(columna => {
const checkboxId = MAPEO_COLUMNAS_A_CHECKBOX[columna];
const checkbox = document.getElementById(checkboxId);
if (!checkbox) return;

const wrapper = checkbox.closest('.form-check');
if (wrapper) {
    wrapper.style.display = '';
}

checkbox.checked = configuracionColumnas.columnasVisibles[columna] || false;
});
}

function aplicarConfiguracionColumnas() {
Object.keys(MAPEO_COLUMNAS_A_CHECKBOX).forEach(columna => {
const checkboxId = MAPEO_COLUMNAS_A_CHECKBOX[columna];
const checkbox = document.getElementById(checkboxId);
if (checkbox) {
configuracionColumnas.columnasVisibles[columna] = checkbox.checked;
}
});

aplicarRestriccionColumnasDireccion();
guardarConfiguracionColumnas();

// Actualizar tabla
actualizarEncabezadosTabla();
mostrarConcursantes();

// Cerrar modal
bootstrap.Modal.getInstance(document.getElementById('modal-config-columnas')).hide();

mostrarExito('Configuración de columnas aplicada correctamente');
}

function actualizarEncabezadosTabla() {
const thead = document.querySelector('#tabla-concursantes-header thead tr');
if (!thead) return;

const encabezados = [];

// Mapear columnas a encabezados
const mapeoEncabezados = {
'numero-concur': 'ID',
'jornada': 'JORNADA',
'dia-grabacion': 'DÍA GRABACIÓN',
'lugar': 'LUGAR',
'nombre': 'NOMBRE',
'foto': 'FOTO',
'edad': 'EDAD',
'ocupacion': 'OCUPACIÓN',
'rr-ss': 'RR SS',
'cuest': 'CUEST',
'combo': 'COMBO',
'xusoker': 'XUSÓKER',
'x': 'X',
'resultado': 'RESULTADO',
'notas-grabacion': 'NOTAS GRABACIÓN',
'guionista': 'GUIONISTA',
'valoracion-guionista': 'VALORACIÓN GUIONISTA',
'estado': 'ESTADO',
'momentos-destacados': 'MOMENTOS DESTACADOS',
'duracion': 'DURACIÓN',
'duracion-direccion': 'DUR. DIRECCIÓN',
'duracion-final': 'DUR. FINAL',
'valoracion-final': 'VALORACIÓN FINAL',
'numero-pgm': 'Nº PGM',
'orden-escaleta': 'ORDEN ESCALETA',
'bonico': 'BONICO'
};

// Construir encabezados visibles (ordenables con indicador)
Object.keys(mapeoEncabezados).forEach(columna => {
if (configuracionColumnas.columnasVisibles[columna]) {
const esNumero = ['numero-concur','resultado','numero-pgm','orden-escaleta','cuest','combo'].includes(columna);
const attrTipo = esNumero ? ' data-tipo="number"' : '';
encabezados.push(`<th class="sortable-header ${claseColumna(columna)}"${attrTipo}>${mapeoEncabezados[columna]}<span class="sort-indicator inactive"></span></th>`);
}
});

// Añadir encabezado de acciones
encabezados.push('<th class="col-acciones">ACCIONES</th>');

thead.innerHTML = encabezados.join('');

// Reasignar listeners de orden y re-inicializar el resizer en la tabla de cabecera
const tablaHeader = document.getElementById('tabla-concursantes-header');
if (tablaHeader) {
if (tablaHeader.dataset.ordenCol == null || tablaHeader.dataset.ordenCol === '') {
    const idIdx = Array.from(tablaHeader.querySelectorAll('thead th'))
        .findIndex(th => th.textContent.trim() === 'ID');
    tablaHeader.dataset.ordenCol = String(idIdx >= 0 ? idIdx : 0);
    tablaHeader.dataset.ordenAsc = String(sortAscConcursantes);
}
tablaHeader.querySelectorAll('thead th').forEach((th, idx) => {
th.style.cursor = 'pointer';
th.onclick = () => {
    if (typeof isTableResizing === 'function' && isTableResizing('tabla-concursantes-header')) return;
    ordenarTablaConcursantes(idx, th.dataset.tipo || 'string');
};
});
if (typeof actualizarIndicadoresOrdenamientoConcursantes === 'function') {
actualizarIndicadoresOrdenamientoConcursantes();
}
try {
    if (typeof TableResizer !== 'undefined') {
        new TableResizer('tabla-concursantes-header', { minWidth: 50, maxWidth: 600 });
    }
} catch (e) {
    console.error('Error al re-inicializar TableResizer en concursantes:', e);
}
}
}

function seleccionarTodasColumnas() {
Object.keys(MAPEO_COLUMNAS_A_CHECKBOX).forEach(columna => {
    const checkbox = document.getElementById(MAPEO_COLUMNAS_A_CHECKBOX[columna]);
    if (checkbox) checkbox.checked = true;
});
}

function deseleccionarTodasColumnas() {
const checkboxes = document.querySelectorAll('#modal-config-columnas input[type="checkbox"]');
checkboxes.forEach(checkbox => {
checkbox.checked = false;
});
}

// Cargar configuración guardada al inicializar
function cargarConfiguracionGuardada() {
try {
const configGuardada = localStorage.getItem(claveConfiguracionColumnasConcursantes());
        console.log('⏱️ DEBUG - Configuración guardada en localStorage:', configGuardada);
        
if (configGuardada) {
const config = JSON.parse(configGuardada);
            console.log('⏱️ DEBUG - Configuración parseada:', config);
            
// Cargar configuración guardada si existe
if (config && config.columnasVisibles) {
                console.log('⏱️ DEBUG - Columnas visibles antes de aplicar configuración:', JSON.stringify(configuracionColumnas.columnasVisibles));
                
// Aplicar configuración guardada solo para las columnas que están en la configuración guardada
Object.keys(config.columnasVisibles).forEach(columna => {
if (configuracionColumnas.columnasVisibles.hasOwnProperty(columna)) {
configuracionColumnas.columnasVisibles[columna] = config.columnasVisibles[columna];
}
});
                
                console.log('⏱️ DEBUG - Columnas visibles después de aplicar configuración:', JSON.stringify(configuracionColumnas.columnasVisibles));
}
if (typeof config.esDireccion === 'boolean') {
    configuracionColumnas.esDireccion = config.esDireccion;
}
guardarConfiguracionColumnasSiCambio(aplicarRestriccionColumnasDireccion());
}
} catch (error) {
console.error('Error al cargar configuración:', error);
}
}

// Event listener para el input de foto en el formulario
document.addEventListener('DOMContentLoaded', function() {
const fotoInput = document.getElementById('foto-concursante');
if (fotoInput) {
fotoInput.addEventListener('change', function(event) {
const file = event.target.files[0];
if (file) {
document.getElementById('foto-nombre').value = file.name;

// Mostrar preview
const reader = new FileReader();
reader.onload = function(e) {
document.getElementById('foto-preview-img').src = e.target.result;
document.getElementById('foto-preview').style.display = 'block';
};
reader.readAsDataURL(file);
}
});
}

const jornadaSelect = document.getElementById('jornada-select');
if (jornadaSelect && !jornadaSelect._busquedaBound) {
    jornadaSelect._busquedaBound = true;
    jornadaSelect.addEventListener('change', () => actualizarRestriccionJornadaEnFormulario());
}

const modalConcursante = document.getElementById('modal-concursante');
if (modalConcursante && !modalConcursante._resetOnHideBound) {
    modalConcursante._resetOnHideBound = true;
    modalConcursante.addEventListener('hidden.bs.modal', async () => {
        await cancelarReciclajePendiente();
        resetFormularioConcursanteNuevo();
        limitarEstadosSegunRol();
        actualizarRestriccionJornadaEnFormulario();
    });
}
    
    // Añadir función para mostrar notas completas (legacy, ya no usada en tabla)
    window.mostrarNotasCompletas = function(event, texto) {
        // Evitar que se active el evento de doble clic
        event.preventDefault();
        
        // Si el usuario está haciendo doble clic, no mostrar el modal
        if (event.detail > 1) {
            return;
        }
        
        // Si el usuario está haciendo clic en un input o está editando, no mostrar el modal
        if (event.target.tagName === 'INPUT' || event.target.classList.contains('editing')) {
            return;
        }
        
        // Mostrar el modal con el texto completo
        const contenidoNotas = document.getElementById('contenido-notas');
        if (contenidoNotas) {
            contenidoNotas.textContent = texto;
            const modal = new bootstrap.Modal(document.getElementById('modal-ver-notas'));
            modal.show();
        }
    };
}); 