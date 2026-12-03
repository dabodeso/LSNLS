// utils.js - Utilidades optimizadas
class Utils {
    // Mostrar alertas optimizado
    static showAlert(message, type = 'info', duration = 4000) {
        const texto = (type === 'danger' || type === 'error')
            ? Utils.prepararTextoUsuario(message)
            : Utils.quitarEmojis(message);
        if (type === 'success') {
            Utils.mostrarToastExito(texto, duration);
            return;
        }
        if (type === 'danger' || type === 'error') {
            Utils.mostrarToastError(texto, duration);
            return;
        }
        Utils._showBootstrapAlert(texto, type, duration);
    }

    static _showBootstrapAlert(message, type = 'info', duration = 4000) {
        console.log(`🔔 Alerta ${type.toUpperCase()}: ${message}`);
        
        // Crear el contenedor de alertas si no existe
        let alertContainer = document.getElementById('alertContainer');
        if (!alertContainer) {
            alertContainer = document.createElement('div');
            alertContainer.id = 'alertContainer';
            alertContainer.style.cssText = `
                position: fixed;
                top: 20px;
                right: 20px;
                z-index: 9999;
                max-width: 400px;
            `;
            document.body.appendChild(alertContainer);
        }

        // Crear la alerta
        const alertDiv = document.createElement('div');
        alertDiv.className = `alert alert-${type} alert-dismissible fade show`;
        alertDiv.innerHTML = `
            ${Utils.sanitizeHTML(String(message == null ? '' : message))}
            <button type="button" class="btn-close" data-bs-dismiss="alert"></button>
        `;

        // Agregar al contenedor
        alertContainer.appendChild(alertDiv);

        // Auto-remover después del tiempo especificado
        setTimeout(() => {
            if (alertDiv.parentNode) {
                alertDiv.remove();
            }
        }, duration);
    }

    // Formatear fecha optimizado
    static formatearFecha(fechaString) {
        if (!fechaString) return 'N/A';
        
        try {
            let d;
            
            // Si la fecha viene en formato ISO (YYYY-MM-DD)
            if (typeof fechaString === 'string' && fechaString.includes('-')) {
                const partes = fechaString.split('-');
                if (partes.length === 3) {
                    const año = parseInt(partes[0]);
                    const mes = parseInt(partes[1]) - 1; // Los meses en JavaScript van de 0-11
                    const dia = parseInt(partes[2]);
                    d = new Date(año, mes, dia);
                } else {
                    d = new Date(fechaString);
                }
            } else {
                d = new Date(fechaString);
            }
            
            // Verificar si la fecha es válida
            if (isNaN(d.getTime())) {
                console.warn('⚠️ Fecha inválida:', fechaString);
                return 'Fecha inválida';
            }
            
            const dia = String(d.getDate()).padStart(2, '0');
            const mes = String(d.getMonth() + 1).padStart(2, '0');
            const anio = d.getFullYear();
            
            // Solo mostrar hora si no es 00:00
            let hora = d.getHours();
            let min = d.getMinutes();
            let horaStr = '';
            if (!isNaN(hora) && !isNaN(min) && (hora !== 0 || min !== 0)) {
                horaStr = ' ' + String(hora).padStart(2, '0') + ':' + String(min).padStart(2, '0');
            }
            
            return `${dia}/${mes}/${anio}${horaStr}`;
        } catch (error) {
            console.warn('⚠️ Error al formatear fecha:', fechaString, error);
            return 'Fecha inválida';
        }
    }

    // Truncar texto optimizado
    static truncateText(text, maxLength) {
        if (!text) return '';
        return text.length > maxLength ? text.substring(0, maxLength) + '...' : text;
    }

    // Escapa texto de la base antes de meterlo en innerHTML
    static escapeHtml(texto) {
        return String(texto == null ? '' : texto)
            .replace(/&/g, '&amp;')
            .replace(/</g, '&lt;')
            .replace(/>/g, '&gt;')
            .replace(/"/g, '&quot;')
            .replace(/'/g, '&#39;');
    }

    // Resalta todas las apariciones del término (sin distinguir mayúsculas).
    // Escapa cada trozo por separado para no romper entidades ni ejecutar HTML.
    // Si la búsqueda está vacía, devuelve el texto escapado y sin marcas.
    static resaltarCoincidencias(texto, termino) {
        const raw = texto == null ? '' : String(texto);
        const busqueda = termino == null ? '' : String(termino);
        if (!busqueda.trim()) return Utils.escapeHtml(raw);
        const patron = busqueda.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
        let regex;
        try {
            regex = new RegExp(patron, 'gi');
        } catch (e) {
            return Utils.escapeHtml(raw);
        }
        let html = '';
        let last = 0;
        for (const match of raw.matchAll(regex)) {
            const index = match.index ?? 0;
            html += Utils.escapeHtml(raw.slice(last, index));
            html += `<mark>${Utils.escapeHtml(match[0])}</mark>`;
            last = index + match[0].length;
            if (match[0].length === 0) break;
        }
        html += Utils.escapeHtml(raw.slice(last));
        return html;
    }

    // Número de caracteres al final de la pregunta, pequeño y sin negrita
    static sufijoCaracteresPregunta(texto) {
        const t = texto == null ? '' : String(texto);
        if (!t) return '';
        return ` <span class="caracteres-pregunta">${t.length}</span>`;
    }

    // Formatear niveles para UI sin el "_" interno de la BBDD
    static formatearNivel(nivel) {
        if (nivel == null) return '';
        const valor = String(nivel);
        if (valor === '_0') return '0';
        return valor.replace(/^_+/, '');
    }

    // Formatear roles para UI sin el prefijo ROLE_ ni "_" inicial
    static formatearRol(rol) {
        if (rol == null) return '';
        return String(rol).replace(/^ROLE_/, '').replace(/^_+/, '');
    }

    // Obtener clase CSS para badges de estado optimizado
    static getEstadoBadgeClass(estado, tipo = 'pregunta') {
        const classes = {
            pregunta: {
                'borrador': 'bg-secondary',
                'para_verificar': 'bg-primary',
                'verificada': 'bg-info',
                'aprobada': 'bg-success',
                'rechazada': 'bg-danger',
                'revisar': 'bg-warning',
                'corregir': 'bg-warning'
            },
            cuestionario: {
                'borrador': 'bg-secondary',
                'creado': 'bg-primary',
                'adjudicado': 'bg-success',
                'grabado': 'bg-info',
                'asignado_jornada': 'bg-warning',
                'asignado_concursantes': 'bg-dark'
            },
            combo: {
                'borrador': 'bg-secondary',
                'creado': 'bg-primary',
                'adjudicado': 'bg-success',
                'grabado': 'bg-info',
                'asignado_jornada': 'bg-warning',
                'asignado_concursantes': 'bg-dark'
            }
        };
        
        return classes[tipo]?.[estado] || 'bg-secondary';
    }

    // Convertir estados de cuestionarios a texto legible en español
    static formatearEstadoCuestionario(estado) {
        const estadosEspanol = {
            'borrador': 'Borrador',
            'creado': 'Creado',
            'adjudicado': 'Adjudicado', 
            'grabado': 'Grabado',
            'asignado_jornada': 'Asignado a Jornada',
            'asignado_concursantes': 'Asignado a Concursantes'
        };
        
        return estadosEspanol[estado] || estado.charAt(0).toUpperCase() + estado.slice(1);
    }

    // Convertir estados de combos a texto legible en español
    static formatearEstadoCombo(estado) {
        const estadosEspanol = {
            'borrador': 'Borrador',
            'creado': 'Creado',
            'adjudicado': 'Adjudicado', 
            'grabado': 'Grabado',
            'asignado_jornada': 'Asignado a Jornada',
            'asignado_concursantes': 'Asignado a Concursantes'
        };
        
        return estadosEspanol[estado] || estado.charAt(0).toUpperCase() + estado.slice(1);
    }

    // Debounce para optimizar búsquedas
    static debounce(func, wait) {
        let timeout;
        return function executedFunction(...args) {
            const later = () => {
                clearTimeout(timeout);
                func(...args);
            };
            clearTimeout(timeout);
            timeout = setTimeout(later, wait);
        };
    }

    static mensajeSoloVer() {
        return 'Solo tienes permiso para ver, no puedes cambiar nada';
    }

    static esRolConsulta() {
        try {
            const actual = (typeof authManager !== 'undefined' && authManager && authManager.currentUser)
                ? authManager.currentUser
                : JSON.parse(localStorage.getItem('usuario') || 'null');
            return !!(actual && actual.rol === 'ROLE_CONSULTA');
        } catch (e) {
            return false;
        }
    }

    static avisoPermiso(defecto) {
        return Utils.esRolConsulta() ? Utils.mensajeSoloVer() : defecto;
    }

    static textoVisible(prefijo, detalle) {
        const texto = detalle == null ? '' : String(detalle);
        if (texto === Utils.mensajeSoloVer()) return Utils.mensajeSoloVer();
        return prefijo + texto;
    }

    // Verificar permisos y mostrar mensaje si no tiene acceso
    static async checkPermissionAndAlert(permission, action) {
        const permissions = await authManager.checkPermissions();
        if (!permissions || !permissions[permission]) {
            Utils.showAlert(Utils.avisoPermiso('No tienes permisos para esta acción.'), 'warning');
            return false;
        }
        return true;
    }

    // Obtener rol requerido para un permiso
    static getRoleRequiredForPermission(permission) {
        const roleMap = {
            canDelete: 'DIRECCION',
            canValidate: 'GUION, VERIFICACION o DIRECCION',
            canVerify: 'GUION, VERIFICACION o DIRECCION',
            canCreate: 'GUION o DIRECCION',
            canEdit: 'GUION o DIRECCION'
        };
        return roleMap[permission] || 'DESCONOCIDO';
    }

    // Confirmar acción destructiva
    static confirmDestructiveAction(message, title = 'Confirmar acción') {
        return confirm(`${title}\n\n${message}\n\nEsta acción no se puede deshacer.`);
    }

    // Sanitizar HTML
    static sanitizeHTML(str) {
        const temp = document.createElement('div');
        temp.textContent = str;
        return temp.innerHTML;
    }

    /** Abre una ruta relativa en una pestaña nueva sin perder la vista actual. */
    static abrirEnNuevaPestana(ruta) {
        if (!ruta) return;
        window.open(ruta, '_blank', 'noopener,noreferrer');
    }

    static estiloToastExito() {
        return { background: 'linear-gradient(to right, #00b09b, #96c93d)' };
    }

    static estiloToastError() {
        return { background: 'linear-gradient(to right, #ff0000, #cc0000)' };
    }

    static estiloToastAviso() {
        return { background: 'linear-gradient(to right, #ffc107, #ff9800)' };
    }

    static mostrarToastExito(mensaje, duration = 3000) {
        const texto = Utils.quitarEmojis(mensaje);
        if (typeof Toastify === 'function') {
            Toastify({
                text: texto,
                duration,
                close: true,
                gravity: 'top',
                position: 'right',
                style: Utils.estiloToastExito()
            }).showToast();
            return;
        }
        Utils._showBootstrapAlert(texto, 'success', duration);
    }

    static mostrarToastError(mensaje, duration = 4000) {
        const texto = Utils.prepararTextoUsuario(mensaje);
        if (typeof Toastify === 'function') {
            Toastify({
                text: texto,
                duration,
                close: true,
                gravity: 'top',
                position: 'right',
                style: Utils.estiloToastError()
            }).showToast();
            return;
        }
        Utils._showBootstrapAlert(texto, 'danger', duration);
    }

    static quitarEmojis(texto) {
        if (texto == null) return '';
        return String(texto)
            .replace(/[\u{1F300}-\u{1FAFF}\u{2600}-\u{27BF}\u{FE0F}\u{200D}]/gu, '')
            .replace(/\s{2,}/g, ' ')
            .trim();
    }

    static esMensajeTecnico(texto) {
        if (texto == null) return true;
        const t = String(texto);
        if (!t.trim()) return true;
        const patrones = [
            /failed to fetch/i,
            /networkerror/i,
            /load failed/i,
            /net::err/i,
            /typeerror/i,
            /referenceerror/i,
            /syntaxerror/i,
            /unexpected token/i,
            /json\.parse/i,
            /is not (a function|defined|iterable)/i,
            /cannot read propert/i,
            /sql(state|exception|syntax)/i,
            /hibernate/i,
            /jdbc/i,
            /org\.springframework/i,
            /org\.hibernate/i,
            /java\.(lang|sql|io|util)/i,
            /nested exception/i,
            /could not (execute|extract|open|obtain|serialize)/i,
            /no enum constant/i,
            /optimistic.?lock/i,
            /objectoptimisticlocking/i,
            /data integrity/i,
            /constraint(violation)?/i,
            /duplicate entry/i,
            /whitelabel/i,
            /http\/1\.[01]/i,
            /content-type:/i,
            /stack trace/i,
            /^\s*at\s+\S+/m,
            /unauthorized:\s*token/i,
            /el body debe ser un json/i,
            /revisa la consola/i,
            /\[object object\]/i,
            /\bundefined\b/i,
            /nullpointer/i,
            /classcastexception/i,
            /transaction.*rolled back/i,
            /deadlock/i,
            /lock wait timeout/i,
            /unknown column/i,
            /doesn't exist/i,
            /data truncated/i,
            /caused by:/i,
            /exception in thread/i,
            /row was updated or deleted/i,
            /was concurrently updated/i,
            /<html/i,
            /status\s*=\s*5\d\d/i
        ];
        return patrones.some(p => p.test(t));
    }

    /** Texto listo para mostrar a una persona que no programa. */
    static prepararTextoUsuario(texto, accion = 'completar la operación') {
        const fallback = `No se ha podido ${accion}. Inténtalo de nuevo.`;
        const t = Utils.quitarEmojis(texto == null ? '' : String(texto));
        if (!t) return fallback;
        const lower = t.toLowerCase();
        if (lower.includes('failed to fetch') || lower.includes('networkerror')
            || lower.includes('load failed') || lower.includes('net::err')) {
            return 'No hay conexión con el servidor. Comprueba tu red e inténtalo de nuevo.';
        }
        if (lower.includes('unauthorized') || lower.includes('token expirado')
            || lower.includes('token inválido') || lower.includes('token invalido') || lower.includes('jwt')) {
            return 'Tu sesión ha caducado. Vuelve a iniciar sesión.';
        }
        if (lower.includes('optimistic') || lower.includes('concurrencia')
            || lower.includes('row was updated') || lower.includes('was concurrently updated')) {
            return 'Otro usuario ha modificado estos datos. Recarga la página e inténtalo de nuevo.';
        }
        if (lower.includes('duplicate entry') || lower.includes('foreign key')
            || lower.includes('constraint') || lower.includes('integridad')) {
            return 'No se puede completar porque hay datos relacionados o duplicados.';
        }
        if (Utils.esMensajeTecnico(t) || Utils.esMensajeHttpGenerico(t)) {
            return fallback;
        }
        return t;
    }

    static instalarFiltroMensajesUsuario() {
        if (typeof Toastify === 'function' && !Toastify._lsnlsFiltrado) {
            const original = Toastify;
            const envuelto = function (opts) {
                if (opts && opts.text != null) {
                    let text = Utils.quitarEmojis(opts.text);
                    if (Utils.esMensajeTecnico(text) || Utils.esMensajeHttpGenerico(text)) {
                        text = Utils.prepararTextoUsuario(text);
                    }
                    opts = Object.assign({}, opts, { text });
                }
                return original.call(this, opts);
            };
            Object.keys(original).forEach(k => { envuelto[k] = original[k]; });
            envuelto._lsnlsFiltrado = true;
            window.Toastify = envuelto;
        }
        if (!window.alert._lsnlsFiltrado) {
            const alertOriginal = window.alert.bind(window);
            window.alert = function (msg) {
                alertOriginal(Utils.prepararTextoUsuario(msg));
            };
            window.alert._lsnlsFiltrado = true;
        }
    }

    /** Detecta textos genéricos del servidor (p. ej. Spring: "Forbidden"). */
    static esMensajeHttpGenerico(texto) {
        if (texto == null || typeof texto !== 'string') return true;
        const t = texto.trim().toLowerCase();
        if (!t) return true;
        const genericos = new Set([
            'forbidden',
            'access denied',
            'access_denied',
            'unauthorized',
            'bad request',
            'not found',
            'method not allowed',
            'internal server error',
            'conflict',
            'payload too large',
            'unsupported media type',
            'too many requests',
            'service unavailable',
            'gateway timeout',
            'error',
            'unknown error'
        ]);
        if (genericos.has(t)) return true;
        if (/^(error|http error)\s*\d{0,3}$/i.test(t)) return true;
        return false;
    }

    /** Extrae un mensaje útil del cuerpo de error (texto plano o JSON de Spring). */
    static extraerDetalleErrorCuerpo(text) {
        if (!text || !String(text).trim()) return '';
        const trimmed = String(text).trim();
        try {
            const json = JSON.parse(trimmed);
            if (typeof json === 'string') {
                return Utils.extraerDetalleErrorCuerpo(json);
            }
            if (json && typeof json === 'object') {
                const candidatos = [json.message, json.mensaje, json.detail, json.error, json.title];
                for (const candidato of candidatos) {
                    if (typeof candidato !== 'string' || !candidato.trim()) continue;
                    const extraido = Utils.extraerDetalleErrorCuerpo(candidato);
                    if (extraido) return extraido;
                    if (!Utils.esMensajeHttpGenerico(candidato) && !Utils.esMensajeTecnico(candidato)) {
                        return candidato.trim();
                    }
                }
            }
        } catch {
            if (!Utils.esMensajeHttpGenerico(trimmed) && !Utils.esMensajeTecnico(trimmed)) {
                return trimmed;
            }
        }
        return '';
    }

    /** Extrae mensaje legible de una Response HTTP fallida (texto plano o JSON). */
    static async mensajeDesdeResponse(response, accion = 'realizar esta acción') {
        let detalle = '';
        try {
            const text = await response.text();
            detalle = Utils.extraerDetalleErrorCuerpo(text);
        } catch {
            // ignorar errores de lectura del body
        }
        return Utils.mensajeErrorHttp(response.status, detalle, accion);
    }

    /** Mensajes HTTP estándar; prioriza el detalle del backend si es claro. */
    static mensajeErrorHttp(status, detalle, accion = 'realizar esta acción') {
        if (Number(status) === 403 && Utils.esRolConsulta()) {
            return Utils.mensajeSoloVer();
        }
        const texto = Utils.extraerDetalleErrorCuerpo(detalle) || (typeof detalle === 'string' ? detalle.trim() : '');
        if (texto && !Utils.esMensajeHttpGenerico(texto) && !Utils.esMensajeTecnico(texto)) {
            return Utils.prepararTextoUsuario(texto, accion);
        }
        switch (status) {
            case 401:
                return 'Tu sesión ha expirado. Vuelve a iniciar sesión.';
            case 403:
                return `No tienes permisos para ${accion}.`;
            case 404:
                return 'El recurso solicitado no existe.';
            case 409:
                return 'Conflicto: la operación no se puede completar en el estado actual.';
            case 413:
                return 'El archivo es demasiado grande. El tamaño máximo permitido es 10MB.';
            case 422:
                return 'Los datos enviados no son válidos.';
            case 500:
                return 'No se ha podido completar la operación. Inténtalo de nuevo.';
            default:
                return `No se ha podido ${accion}. Inténtalo de nuevo.`;
        }
    }

    /** Normaliza errores de fetch directo o de apiManager a mensaje para el usuario. */
    static mensajeErrorApi(error, accion = 'realizar esta acción') {
        if (!error) {
            return `Error al ${accion}.`;
        }
        const msg = (error.message || String(error)).trim();
        if (!msg) {
            return `Error al ${accion}.`;
        }
        if (msg.includes('UNAUTHORIZED')) {
            return 'Tu sesión ha expirado. Vuelve a iniciar sesión.';
        }
        const match = msg.match(/^(\d{3}):\s*(.*)$/s);
        if (match) {
            const status = parseInt(match[1], 10);
            const detalle = match[2].trim();
            return Utils.mensajeErrorHttp(status, detalle, accion);
        }
        const detalle = Utils.extraerDetalleErrorCuerpo(msg);
        if (detalle) {
            return Utils.prepararTextoUsuario(detalle, accion);
        }
        return Utils.prepararTextoUsuario(msg, accion);
    }

    /** Factor de una pregunta de combo (API plana o anidada). */
    static extraerFactorPreguntaCombo(item) {
        if (!item || typeof item !== 'object') return '';
        const anidada = (item.pregunta && typeof item.pregunta === 'object') ? item.pregunta : null;
        return item.factorMultiplicacion ?? item.factor ?? anidada?.factorMultiplicacion ?? anidada?.factor ?? '';
    }

    /** Slot/posición estable para desempate al ordenar por multiplicador. */
    static extraerPosicionPreguntaCombo(item) {
        if (!item || typeof item !== 'object') return 999;
        const anidada = (item.pregunta && typeof item.pregunta === 'object') ? item.pregunta : null;
        const pos = item.posicion ?? anidada?.posicion;
        if (pos != null && Number.isFinite(Number(pos))) return Number(pos);
        const slotRaw = String(item.slot || anidada?.slot || '');
        const slot = parseInt(slotRaw.replace(/\D/g, ''), 10);
        return Number.isFinite(slot) ? slot : 999;
    }

    /**
     * Valor numérico del multiplicador para ordenar de menor a mayor.
     * X / 0 / vacío se tratan como el más alto (derecha).
     */
    static valorNumericoMultiplicador(factor) {
        const raw = String(factor ?? '').trim().toUpperCase();
        if (!raw || raw === 'X') return Number.POSITIVE_INFINITY;
        const n = parseInt(raw.replace(/[^0-9]/g, ''), 10);
        if (!Number.isFinite(n) || n === 0) return Number.POSITIVE_INFINITY;
        return n;
    }

    static formatearMultiplicador(factor) {
        const raw = String(factor ?? '').trim();
        if (!raw) return '';
        const n = Utils.valorNumericoMultiplicador(raw);
        if (!Number.isFinite(n)) {
            const up = raw.toUpperCase();
            return (up === '0' || up === 'X') ? 'X' : raw.toUpperCase();
        }
        return `X${n}`;
    }

    /** Ordena preguntas de combo: multiplicador ascendente, luego slot/posición, luego índice original. */
    static ordenarPreguntasPorMultiplicador(preguntas) {
        return [...(preguntas || [])]
            .map((item, index) => ({ item, index }))
            .sort((a, b) => {
                const va = Utils.valorNumericoMultiplicador(Utils.extraerFactorPreguntaCombo(a.item));
                const vb = Utils.valorNumericoMultiplicador(Utils.extraerFactorPreguntaCombo(b.item));
                if (va !== vb) return va - vb;
                const pa = Utils.extraerPosicionPreguntaCombo(a.item);
                const pb = Utils.extraerPosicionPreguntaCombo(b.item);
                if (pa !== pb) return pa - pb;
                return a.index - b.index;
            })
            .map(x => x.item);
    }
}

// Funciones globales para compatibilidad
function showAlert(message, type, duration) {
    Utils.showAlert(message, type, duration);
}

function formatearFecha(fechaString) {
    return Utils.formatearFecha(fechaString);
}

function truncateText(text, maxLength) {
    return Utils.truncateText(text, maxLength);
}

function mostrarBotonAdminNavbar() {
    const usuario = JSON.parse(localStorage.getItem('usuario') || '{}');
    const navAdmin = document.getElementById('nav-admin');
    if (usuario && usuario.rol === 'ROLE_ADMIN' && navAdmin) {
        navAdmin.style.display = '';
    } else if (navAdmin) {
        navAdmin.style.display = 'none';
    }
    // Mostrar nombre de usuario
    const usuarioActual = document.getElementById('usuario-actual');
    if (usuarioActual && usuario && usuario.nombre) {
        usuarioActual.textContent = usuario.nombre;
    }
}

// Funciones para mostrar mensajes de error y éxito
function mostrarError(mensaje) {
    Utils.mostrarToastError(mensaje);
}

function mostrarExito(mensaje) {
    Utils.mostrarToastExito(mensaje);
}

if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', () => Utils.instalarFiltroMensajesUsuario());
} else {
    Utils.instalarFiltroMensajesUsuario();
}

console.log('🛠️ Utils cargado y optimizado');

/**
 * Recarga la vista de la página actual manteniendo filtros y paginación activos.
 */
window.refrescarPaginaActual = async function refrescarPaginaActual() {
    const path = (window.location.pathname || '').toLowerCase();
    try {
        if (path.includes('pregunta')) {
            if (window.PreguntasManager?.modoDestacado && typeof PreguntasManager.irAPreguntaPorId === 'function') {
                const idDest = PreguntasManager.obtenerIdDesdeUrl?.() || PreguntasManager.preguntas?.[0]?.id;
                if (idDest != null) await PreguntasManager.irAPreguntaPorId(idDest);
            } else if (window.PreguntasManager?.recargarConFiltros) {
                await PreguntasManager.recargarConFiltros();
            }
            if (window.TemasManager?.cargarTemas) {
                await TemasManager.cargarTemas();
                if (window.TemasManager.cargarSubtemas) await TemasManager.cargarSubtemas();
                if (window.TemasManager.cargarEstadisticas) await TemasManager.cargarEstadisticas();
            }
        } else if (path.includes('cuestionario')) {
            if (window.CuestionariosManager?.modoDestacado && typeof CuestionariosManager.cargarDestacado === 'function') {
                const idDest = CuestionariosManager.obtenerIdDesdeUrl?.() || CuestionariosManager.cuestionarios?.[0]?.id;
                if (idDest != null) await CuestionariosManager.cargarDestacado(idDest);
            } else if (window.CuestionariosManager?.recargarConFiltros) {
                await CuestionariosManager.recargarConFiltros();
            }
            if (window.TematicasManager?.cargarTematicas) {
                await TematicasManager.cargarTematicas();
                if (window.TematicasManager.cargarEstadisticas) await TematicasManager.cargarEstadisticas();
            }
        } else if (path.includes('combo')) {
            if (window.CombosManager?.modoDestacado && typeof CombosManager.cargarDestacado === 'function') {
                const idDest = CombosManager.obtenerIdDesdeUrl?.() || CombosManager.combos?.[0]?.id;
                if (idDest != null) await CombosManager.cargarDestacado(idDest);
            } else if (window.CombosManager?.recargarConFiltros) {
                await CombosManager.recargarConFiltros();
            }
        } else if (path.includes('concursante')) {
            if (typeof refrescarVistaConcursantes === 'function') {
                await refrescarVistaConcursantes();
            } else if (typeof cargarConcursantes === 'function') {
                await cargarConcursantes(false);
            }
        } else if (path.includes('programa')) {
            if (typeof refrescarVistaProgramas === 'function') {
                await refrescarVistaProgramas();
            } else if (typeof recargarProgramas === 'function') {
                await recargarProgramas();
            }
        } else if (path.includes('jornada')) {
            if (window.JornadasManager?.recargarConFiltros) {
                await JornadasManager.recargarConFiltros();
            }
        } else if (path.includes('administracion')) {
            if (typeof cargarUsuarios === 'function') {
                await cargarUsuarios();
            }
        }
    } catch (e) {
        console.error('[refrescarPaginaActual] Error:', e);
    }
};

/**
 * Desplegable con caja de búsqueda (temática / subtema).
 * Espera: hidden + botón toggle + input search + contenedor de opciones.
 */
window.FiltroBuscable = {
    init({ hiddenId, toggleId, searchId, optionsId, items, emptyLabel = 'Todos', emptyValue = '', onChange }) {
        const hidden = document.getElementById(hiddenId);
        const toggle = document.getElementById(toggleId);
        const search = document.getElementById(searchId);
        const cont = document.getElementById(optionsId);
        if (!hidden || !toggle || !search || !cont) return;

        const lista = Array.isArray(items) ? items.filter(Boolean) : [];
        const etiquetaVacia = emptyLabel || 'Todos';

        const render = (filtro = '') => {
            const q = (filtro || '').trim().toLowerCase();
            cont.innerHTML = '';
            const visibles = [etiquetaVacia, ...lista].filter(t =>
                String(t).toLowerCase().includes(q)
            );
            if (visibles.length === 0) {
                cont.innerHTML = '<div class="px-2 py-1 text-muted small">Sin resultados</div>';
                return;
            }
            visibles.forEach(t => {
                const btn = document.createElement('button');
                btn.type = 'button';
                btn.className = 'dropdown-item';
                btn.textContent = t;
                btn.onclick = () => {
                    const valor = t === etiquetaVacia ? emptyValue : t;
                    hidden.value = valor;
                    toggle.textContent = valor || etiquetaVacia;
                    search.value = '';
                    document.body.click();
                    if (typeof onChange === 'function') onChange(valor);
                };
                cont.appendChild(btn);
            });
        };

        render('');
        search.oninput = () => render(search.value || '');
        search.onkeydown = (e) => e.stopPropagation();

        const menu = toggle.closest('.dropdown')?.querySelector('.dropdown-menu');
        if (menu && !menu._filtroBuscableBound) {
            menu._filtroBuscableBound = true;
            menu.addEventListener('click', (e) => e.stopPropagation());
        }
        if (!toggle._filtroBuscableFocus) {
            toggle._filtroBuscableFocus = true;
            toggle.addEventListener('shown.bs.dropdown', () => {
                search.value = '';
                render('');
                setTimeout(() => search.focus(), 0);
            });
        }

        // Si el valor actual ya no está en la lista, resetear etiqueta
        const actual = hidden.value || '';
        if (!actual) {
            toggle.textContent = etiquetaVacia;
        } else if (!lista.includes(actual)) {
            hidden.value = emptyValue;
            toggle.textContent = etiquetaVacia;
        } else {
            toggle.textContent = actual;
        }
    },

    setEmpty(hiddenId, toggleId, emptyLabel = 'Todos') {
        const hidden = document.getElementById(hiddenId);
        const toggle = document.getElementById(toggleId);
        if (hidden) hidden.value = '';
        if (toggle) toggle.textContent = emptyLabel;
    }
};