// Módulo de gestión de preguntas
const PreguntasManager = {
    preguntas: [],
    paginaActual: 0,
    tamanioPagina: 25,
    totalPreguntas: 0,
    totalPaginas: 0,
    cargando: false,
    lastScrollY: 0,
    modoDestacado: false,
    _guardandoPregunta: false,
    _ultimaFirmaGuardado: null,
    _ultimoToastExitoKey: null,
    _ultimoToastExitoAt: 0,
    filtros: {
        tematica: '',
        nivel: '',
        estado: '',
        subtema: '',
        texto: '' // busca en pregunta y respuesta
    },
    orden: {
        columna: null,
        asc: false
    },

    /** Mismo orden que el filtro #filtro-estado en preguntas.html */
    ORDEN_ESTADOS_PREGUNTA: [
        'borrador', 'para_verificar', 'verificada', 'revisar', 'corregir',
        'para_aprobar', 'rechazada', 'aprobada', 'usada'
    ],

    formatearEstadoPregunta(estado) {
        if (estado === 'para_verificar') return 'Para verificar';
        if (estado === 'para_aprobar') return 'Para aprobar';
        if (!estado) return '';
        return estado.charAt(0).toUpperCase() + estado.slice(1);
    },

    ordenarEstadosPregunta(estados) {
        const unicos = [...new Set(estados)];
        return unicos.sort((a, b) => {
            const ia = this.ORDEN_ESTADOS_PREGUNTA.indexOf(a);
            const ib = this.ORDEN_ESTADOS_PREGUNTA.indexOf(b);
            return (ia === -1 ? 999 : ia) - (ib === -1 ? 999 : ib);
        });
    },

    obtenerIdDesdeUrl() {
        const id = new URLSearchParams(window.location.search).get('id');
        if (!id || !/^\d+$/.test(String(id).trim())) return null;
        return parseInt(id, 10);
    },

    limpiarIdUrl() {
        try {
            const url = new URL(window.location.href);
            url.searchParams.delete('id');
            window.history.replaceState({}, '', url.pathname + url.search + url.hash);
        } catch (_) {}
    },

    mostrarAvisoDestacado(id) {
        let aviso = document.getElementById('aviso-pregunta-destacada');
        if (!aviso) {
            const contenedor = document.getElementById('tabla-preguntas-container');
            if (!contenedor) return;
            aviso = document.createElement('div');
            aviso.id = 'aviso-pregunta-destacada';
            aviso.className = 'alert alert-info d-flex justify-content-between align-items-center py-2 mb-2';
            contenedor.parentElement?.insertBefore(aviso, contenedor);
        }
        aviso.innerHTML = `
            <span><i class="fas fa-link me-1"></i> Vista directa de la pregunta <strong>#${id}</strong></span>
            <button type="button" class="btn btn-sm btn-outline-primary" onclick="PreguntasManager.salirModoDestacado()">Ver listado completo</button>
        `;
        aviso.style.display = '';
    },

    ocultarAvisoDestacado() {
        const aviso = document.getElementById('aviso-pregunta-destacada');
        if (aviso) aviso.style.display = 'none';
    },

    salirModoDestacado() {
        this.modoDestacado = false;
        this.ocultarAvisoDestacado();
        this.limpiarIdUrl();
        this.paginaActual = 0;
        return this.cargarPreguntas(true);
    },

    leerFiltrosDesdeDom() {
        return {
            estado: document.getElementById('filtro-estado')?.value || '',
            autoria: document.getElementById('filtro-autoria')?.value || '',
            nivel: document.getElementById('filtro-nivel')?.value || '',
            tematica: document.getElementById('filtro-tematica')?.value || '',
            subtema: document.getElementById('filtro-subtema')?.value || '',
            texto: document.getElementById('filtro-texto')?.value?.trim() || '',
        };
    },

    tieneFiltrosActivos(filtros = this.filtros) {
        const f = filtros || {};
        return !!(f.estado || f.autoria || f.nivel || f.tematica || f.subtema || f.texto);
    },

    preguntaVisibleConFiltros(pregunta) {
        const f = this.leerFiltrosDesdeDom();
        if (!this.tieneFiltrosActivos(f)) return true;
        const estado = pregunta?.estado == null ? '' : String(pregunta.estado);
        if (f.estado && !f.estado.split(',').includes(estado)) return false;
        if (f.nivel && String(pregunta?.nivel || '') !== f.nivel) return false;
        if (f.tematica && !(pregunta?.tematica || '').toLowerCase().includes(f.tematica.toLowerCase())) return false;
        if (f.subtema && !(pregunta?.subtema || '').toLowerCase().includes(f.subtema.toLowerCase())) return false;
        if (f.autoria) {
            const autor = (pregunta?.autor || pregunta?.creacionUsuarioNombre || '').toLowerCase();
            if (!autor.includes(f.autoria.toLowerCase())) return false;
        }
        if (f.texto) {
            const texto = f.texto.toLowerCase();
            const enPregunta = (pregunta?.pregunta || '').toLowerCase().includes(texto);
            const enRespuesta = (pregunta?.respuesta || '').toLowerCase().includes(texto);
            if (!enPregunta && !enRespuesta) return false;
        }
        return true;
    },

    pintarPreguntaGuardada(pregunta, esNueva) {
        if (!pregunta || pregunta.id == null) return;
        const id = Number(pregunta.id);
        const fila = { ...pregunta, id };
        const idUrl = this.obtenerIdDesdeUrl?.() || null;
        const vistaDirecta = this.modoDestacado || idUrl != null;
        const yaEsLaUnica = this.modoDestacado && this.preguntas.length === 1 && Number(this.preguntas[0].id) === id;
        // Importante: evaluar yaEsLaUnica antes que el flag de alta para cortocircuitar bien.
        if (vistaDirecta && !yaEsLaUnica && (esNueva || idUrl == null || idUrl === id)) {
            if (esNueva || idUrl == null || idUrl !== id) {
                try {
                    const url = new URL(window.location.href);
                    url.searchParams.set('id', String(id));
                    window.history.replaceState({}, '', url.pathname + url.search + url.hash);
                } catch (_) {}
            }
            this.modoDestacado = true;
            this.preguntas = [fila];
            this.paginaActual = 0;
            this.totalPaginas = 1;
            this.totalPreguntas = 1;
            this.mostrarAvisoDestacado(id);
            this.mostrarPreguntas();
            this.actualizarPaginacion();
            return;
        }
        const idx = this.preguntas.findIndex(p => Number(p.id) === id);
        if (!this.preguntaVisibleConFiltros(fila)) {
            if (idx !== -1) {
                this.preguntas.splice(idx, 1);
                if (this.totalPreguntas > 0) this.totalPreguntas--;
                this.totalPaginas = Math.max(1, Math.ceil(this.totalPreguntas / this.tamanioPagina));
            }
            this.mostrarPreguntas();
            this.actualizarPaginacion();
            return;
        }
        if (idx !== -1) {
            this.preguntas[idx] = { ...this.preguntas[idx], ...fila };
        } else if (esNueva) {
            this.preguntas.unshift(fila);
            if (this.preguntas.length > this.tamanioPagina) this.preguntas.pop();
            this.totalPreguntas = (this.totalPreguntas || 0) + 1;
            this.totalPaginas = Math.max(1, Math.ceil(this.totalPreguntas / this.tamanioPagina));
        } else {
            return;
        }
        this.mostrarPreguntas();
        this.actualizarPaginacion();
    },

    quitarPreguntaDeListado(id) {
        const antes = this.preguntas.length;
        this.preguntas = this.preguntas.filter(p => Number(p.id) !== Number(id));
        if (this.preguntas.length < antes && this.totalPreguntas > 0) {
            this.totalPreguntas--;
            this.totalPaginas = Math.max(1, Math.ceil(this.totalPreguntas / this.tamanioPagina));
        }
        this.mostrarPreguntas();
        this.actualizarPaginacion();
    },

    construirParamsFiltrar(filtros, page = this.paginaActual) {
        const params = new URLSearchParams({
            page: String(page),
            size: String(this.tamanioPagina),
            sortBy: this.orden.columna || 'id',
            sortDir: this.orden.asc ? 'asc' : 'desc',
        });
        if (filtros.estado) params.append('estado', filtros.estado);
        if (filtros.autoria) params.append('autoria', filtros.autoria);
        if (filtros.nivel) params.append('nivel', filtros.nivel);
        if (filtros.tematica) params.append('tematica', filtros.tematica);
        if (filtros.subtema) params.append('subtema', filtros.subtema);
        if (filtros.texto) params.append('texto', filtros.texto);
        return params;
    },

    async cargarPreguntas(resetear = true) {
        try {
            // Vista directa (?id=): la URL manda aunque el flag se haya perdido
            const idUrl = this.obtenerIdDesdeUrl?.() || null;
            if (this.modoDestacado || idUrl != null) {
                const idDestacado = idUrl || (this.preguntas[0] && this.preguntas[0].id);
                if (idDestacado != null) {
                    const ok = await this.irAPreguntaPorId(idDestacado);
                    if (ok) return;
                    this.modoDestacado = false;
                    this.limpiarIdUrl();
                }
            }
            this.lastScrollY = window.scrollY || window.pageYOffset || 0;
            console.log('🔄 [CARGAR] Iniciando carga de preguntas, resetear:', resetear);
            console.log('🔄 [CARGAR] Estado actual - paginaActual:', this.paginaActual, 'preguntas.length:', this.preguntas.length);
            
            // Inicializar estado de ordenamiento si no existe
            if (!this.orden.columna) {
                this.orden.columna = 'id';
                this.orden.asc = false;
                console.log('🔄 [CARGAR] Inicializando ordenamiento por defecto - columna: id, asc: false (más recientes primero)');
            }
            
            if (!authManager.isAuthenticated()) {
                console.error('Usuario no autenticado');
                return;
            }

            if (resetear) {
                this.paginaActual = 0;
                this.preguntas = [];
                console.log('🔄 [CARGAR] Reset completado - paginaActual:', this.paginaActual, 'preguntas.length:', this.preguntas.length);
            }

            this.cargando = true;
            this.mostrarEstadoCarga();

            const params = new URLSearchParams({
                page: this.paginaActual,
                size: this.tamanioPagina,
                sortBy: this.orden.columna || 'id',
                sortDir: this.orden.asc ? 'asc' : 'desc'
            });

            console.log('🔄 [CARGAR] Parámetros de consulta:', params.toString());
            console.log('🔄 [CARGAR] URL:', `/api/preguntas?${params}`);

            const response = await fetch(`/api/preguntas?${params}`, {
                headers: authManager.getAuthHeaders()
            });

            if (!response.ok) {
                throw new Error('Error al cargar las preguntas');
            }

            const data = await response.json();
            console.log('✅ [CARGAR] Respuesta del servidor:', data);
            console.log('✅ [CARGAR] Elementos recibidos:', data.content.length);
            console.log('✅ [CARGAR] Total elementos:', data.totalElements);
            console.log('✅ [CARGAR] Total páginas:', data.totalPages);
            console.log('✅ [CARGAR] Página actual:', data.number);
            
            // Log detallado de la primera pregunta para verificar codificación
            if (data.content.length > 0) {
                const primera = data.content[0];
                console.log('🔍 [CARGAR] Muestra primera pregunta recibida:');
                console.log('  - ID:', primera.id);
                console.log('  - Pregunta:', primera.pregunta);
                console.log('  - Autor:', primera.autor);
                console.log('  - Bytes de pregunta:', Array.from(primera.pregunta).map(c => c.charCodeAt(0)));
            }
            
            if (resetear) {
                this.preguntas = data.content;
                console.log('✅ [CARGAR] Preguntas reseteadas, nueva longitud:', this.preguntas.length);
            } else {
                const longitudAnterior = this.preguntas.length;
                this.preguntas = [...this.preguntas, ...data.content];
                console.log('✅ [CARGAR] Preguntas añadidas, longitud anterior:', longitudAnterior, 'nueva longitud:', this.preguntas.length);
            }
            
            this.totalPreguntas = data.totalElements;
            this.totalPaginas = data.totalPages;
            this.paginaActual = data.number;
            
            console.log('✅ [CARGAR] Estado finalizado - totalPreguntas:', this.totalPreguntas, 'totalPaginas:', this.totalPaginas, 'paginaActual:', this.paginaActual);
            
            this.mostrarPreguntas();
            setTimeout(() => { window.scrollTo({ top: this.lastScrollY || 0, behavior: 'auto' }); }, 0);
            
            // Actualizar indicadores visuales después de cargar
            if (typeof actualizarIndicadoresOrdenamientoPreguntas === 'function') {
                actualizarIndicadoresOrdenamientoPreguntas();
            }
        } catch (error) {
            if (error && error.message && error.message.startsWith('401')) {
                // No mostrar mensaje, la redirección ya ocurre en api.js
                return;
            }
            console.error('Error al cargar preguntas:', error);
            Toastify({
                text: `Error: ${error.message}`,
                duration: 3000,
                close: true,
                gravity: "top",
                position: "right",
                style: {
                    background: "linear-gradient(to right, #ff0000, #cc0000)",
                }
            }).showToast();
        } finally {
            this.cargando = false;
            this.ocultarEstadoCarga();
            // Actualizar paginación DESPUÉS de establecer cargando = false
            this.actualizarPaginacion();
        }
    },

    async irAPagina(pagina) {
        console.log('🔄 [PAGINACIÓN] Navegando a página:', pagina);
        
        if (this.cargando) {
            console.log('❌ [PAGINACIÓN] Ya está cargando, abortando...');
            return;
        }

        if (this.modoDestacado) {
            this.modoDestacado = false;
            this.ocultarAvisoDestacado();
            this.limpiarIdUrl();
        }
        
        if (pagina < 0 || pagina >= this.totalPaginas) {
            console.log('❌ [PAGINACIÓN] Página inválida:', pagina);
            return;
        }
        
        this.paginaActual = pagina;
        this.cargando = true;
        this.mostrarEstadoCarga();
        
        try {
            // Determinar si hay filtros activos
            const hayFiltrosActivos = this.tieneFiltrosActivos(this.filtros);
            
            if (hayFiltrosActivos) {
                console.log('🔍 [PAGINACIÓN] Cargando página con filtros activos...');
                
                const params = this.construirParamsFiltrar(this.filtros, this.paginaActual);
                
                console.log('🔍 [PAGINACIÓN] Parámetros con ordenamiento:', params.toString());
                
                const response = await fetch(`/api/preguntas/filtrar?${params.toString()}`, {
                    headers: authManager.getAuthHeaders()
                });
                if (!response.ok) {
                    throw new Error('Error al cargar página con filtros');
                }
                const data = await response.json();
                console.log('🔍 [PAGINACIÓN] Datos recibidos con filtros:', data);
                this.preguntas = data.content || [];
                this.totalPreguntas = data.totalElements || 0;
                this.totalPaginas = data.totalPages || 1;
            } else {
                console.log('🔄 [PAGINACIÓN] Cargando página sin filtros...');
                
                const params = new URLSearchParams({
                    page: this.paginaActual,
                    size: this.tamanioPagina,
                    sortBy: this.orden.columna || 'id',
                    sortDir: this.orden.asc ? 'asc' : 'desc'
                });
                
                console.log('🔄 [PAGINACIÓN] Parámetros sin filtros:', params.toString());
                
                const response = await fetch(`/api/preguntas?${params.toString()}`, {
                    headers: authManager.getAuthHeaders()
                });
                if (!response.ok) {
                    throw new Error('Error al cargar página');
                }
                const data = await response.json();
                console.log('🔄 [PAGINACIÓN] Datos recibidos sin filtros:', data);
                this.preguntas = data.content || [];
                this.totalPreguntas = data.totalElements || 0;
                this.totalPaginas = data.totalPages || 1;
            }
            
            this.mostrarPreguntas();
            this.actualizarPaginacion();
            
        } catch (error) {
            console.error('❌ [PAGINACIÓN] Error al cargar página:', error);
            Toastify({
                text: `Error: ${error.message}`,
                duration: 3000,
                close: true,
                gravity: 'top',
                position: 'right',
                style: { background: 'linear-gradient(to right, #ff0000, #cc0000)' }
            }).showToast();
        } finally {
            this.cargando = false;
            this.ocultarEstadoCarga();
        }
    },

    mostrarEstadoCarga() {
        const tbody = document.querySelector('#tabla-preguntas');
        if (tbody) {
            tbody.innerHTML = '<tr><td colspan="14" class="text-center"><i class="fas fa-spinner fa-spin"></i> Cargando preguntas...</td></tr>';
        }
    },

    ocultarEstadoCarga() {
        // El estado de carga se oculta automáticamente cuando se muestran las preguntas
    },

    actualizarPaginacion() {
        console.log('🔄 [PAGINACION] Actualizando paginación con botones de páginas...');
        console.log('🔄 [PAGINACION] Estado - preguntas.length:', this.preguntas.length, 'totalPreguntas:', this.totalPreguntas, 'paginaActual:', this.paginaActual, 'totalPaginas:', this.totalPaginas);
        
        // Usar el contenedor de paginación del HTML
        const paginacionContainer = document.getElementById('paginacion-preguntas');
        const infosPaginacion = [
            document.getElementById('info-paginacion'),
            document.getElementById('info-paginacion-top')
        ].filter(Boolean);
        
        if (!paginacionContainer) {
            console.error('❌ [PAGINACION] Contenedor de paginación no encontrado');
            return;
        }

        if (this.modoDestacado && this.preguntas.length === 1) {
            infosPaginacion.forEach(el => {
                el.textContent = `Pregunta #${this.preguntas[0].id} (vista directa)`;
            });
            paginacionContainer.innerHTML = '';
            return;
        }

        // Actualizar información de paginación (arriba y abajo)
        const inicio = (this.paginaActual * this.tamanioPagina) + 1;
        const fin = Math.min((this.paginaActual + 1) * this.tamanioPagina, this.totalPreguntas);
        const textoInfo = `Mostrando ${inicio}-${fin} de ${this.totalPreguntas} preguntas`;
        infosPaginacion.forEach(el => { el.textContent = textoInfo; });

        // Limpiar botones existentes
        paginacionContainer.innerHTML = '';

        if (this.totalPaginas <= 1) {
            console.log('✅ [PAGINACION] Solo hay una página, no se muestran botones');
            return;
        }

        // Crear botón "Primera"
        const primeraPagina = document.createElement('li');
        primeraPagina.className = `page-item ${this.paginaActual === 0 ? 'disabled' : ''}`;
        primeraPagina.innerHTML = `<a class="page-link" href="#" onclick="PreguntasManager.irAPagina(0)">Primera</a>`;
        paginacionContainer.appendChild(primeraPagina);

        // Crear botón "Anterior"
        const paginaAnterior = document.createElement('li');
        paginaAnterior.className = `page-item ${this.paginaActual === 0 ? 'disabled' : ''}`;
        paginaAnterior.innerHTML = `<a class="page-link" href="#" onclick="PreguntasManager.irAPagina(${this.paginaActual - 1})">Anterior</a>`;
        paginacionContainer.appendChild(paginaAnterior);

        // Calcular rango de páginas a mostrar
        const inicioRango = Math.max(0, this.paginaActual - 2);
        const finRango = Math.min(this.totalPaginas - 1, this.paginaActual + 2);

        // Mostrar páginas en el rango
        for (let i = inicioRango; i <= finRango; i++) {
            const pagina = document.createElement('li');
            pagina.className = `page-item ${i === this.paginaActual ? 'active' : ''}`;
            pagina.innerHTML = `<a class="page-link" href="#" onclick="PreguntasManager.irAPagina(${i})">${i + 1}</a>`;
            paginacionContainer.appendChild(pagina);
        }

        // Crear botón "Siguiente"
        const paginaSiguiente = document.createElement('li');
        paginaSiguiente.className = `page-item ${this.paginaActual >= this.totalPaginas - 1 ? 'disabled' : ''}`;
        paginaSiguiente.innerHTML = `<a class="page-link" href="#" onclick="PreguntasManager.irAPagina(${this.paginaActual + 1})">Siguiente</a>`;
        paginacionContainer.appendChild(paginaSiguiente);

        // Crear botón "Última"
        const ultimaPagina = document.createElement('li');
        ultimaPagina.className = `page-item ${this.paginaActual >= this.totalPaginas - 1 ? 'disabled' : ''}`;
        ultimaPagina.innerHTML = `<a class="page-link" href="#" onclick="PreguntasManager.irAPagina(${this.totalPaginas - 1})">Última</a>`;
        paginacionContainer.appendChild(ultimaPagina);

        console.log('✅ [PAGINACION] Botones de paginación creados correctamente');
    },

    mostrarPreguntas() {
        const tbody = document.querySelector('#tabla-preguntas');
        if (!tbody) {
            console.error('No se encontró el elemento tabla-preguntas');
            return;
        }
        
        // Guardar la posición actual del scroll antes de modificar la tabla
        const scrollPosition = window.scrollY;
        const isAddingMore = this.preguntas.length > tbody.children.length;
        
        if (isAddingMore) {
            console.log('📍 [MOSTRAR] Añadiendo más preguntas, posición del scroll guardada:', scrollPosition);
        }
        
        tbody.innerHTML = '';

        const terminoBusqueda = document.getElementById('filtro-texto')?.value || '';

        // Las preguntas ya vienen filtradas y ordenadas del servidor
        this.preguntas.forEach((pregunta, index) => {
            // Log para verificar la codificación en el renderizado
            if (index === 0) {
                console.log('🎨 [MOSTRAR] Renderizando primera pregunta:');
                console.log('  - ID:', pregunta.id);
                console.log('  - Pregunta original:', pregunta.pregunta);
                console.log('  - Pregunta en HTML:', pregunta.pregunta ?? '');
                console.log('  - Bytes de pregunta:', Array.from(pregunta.pregunta || '').map(c => c.charCodeAt(0)));
            }
            const tr = document.createElement('tr');
            tr.setAttribute('data-id', pregunta.id);
            tr.setAttribute('oncontextmenu', `showContextMenu(event, ${pregunta.id}, 'pregunta')`);
            tr.innerHTML = `
                <td data-column="id">${pregunta.id ?? ''}</td>
                <td data-column="creacionUsuario" style="background-color: #f8f9fa; font-style: italic;">${pregunta.autor ?? pregunta.creacionUsuarioNombre ?? ''}</td>
                <td data-column="nivel" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'nivel', this)"><span class="${this.getNivelColor(pregunta.nivel)}">${Utils.formatearNivel(pregunta.nivel)}</span></td>
                <td data-column="tematica" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'tematica', this)">${pregunta.tematica ?? ''}</td>
                <td data-column="subtema" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'subtema', this)">${(pregunta.subtema ?? '').split(',').map(s => s.trim()).filter(Boolean).join(', ')}</td>
                <td data-column="pregunta" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'pregunta', this)" style="white-space:pre-line; word-break:break-word; max-width:300px;">${Utils.resaltarCoincidencias(pregunta.pregunta ?? '', terminoBusqueda)}</td>
                <td data-column="respuesta" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'respuesta', this)">${Utils.resaltarCoincidencias(pregunta.respuesta ?? '', terminoBusqueda)}</td>
                <td data-column="datosExtra" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'datosExtra', this)">${pregunta.datosExtra ?? ''}</td>
                <td data-column="fuentes" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'fuentes', this)">${this.linkify(pregunta.fuentes ?? '')}</td>
                <td data-column="verificacionUsuario">${pregunta.verificacion ?? ''}</td>
                <td data-column="notasVerificacion" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'notasVerificacion', this)">${pregunta.notasVerificacion ?? ''}</td>
                <td data-column="notasDireccion" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'notasDireccion', this)">${pregunta.notasDireccion ?? ''}</td>
                <td data-column="estado" ondblclick="PreguntasManager.editarCelda(${pregunta.id}, 'estado', this)"><span class="badge ${this.getEstadoColor(pregunta.estado)}">${pregunta.estado ?? ''}</span>${pregunta.estadoDisponibilidad ? `<div class="small text-muted">${pregunta.estadoDisponibilidad}</div>` : ''}</td>
                <td data-column="acciones">
                    <button class="btn btn-sm btn-primary me-1" onclick="PreguntasManager.editarPregunta(${pregunta.id})" title="Editar pregunta">
                        <i class="fas fa-edit"></i>
                    </button>
                    <button class="btn btn-sm btn-info me-1" onclick="PreguntasManager.buscarAparicionesDesdeLista(${pregunta.id})" title="Buscar apariciones">
                        <i class="fas fa-search"></i>
                    </button>
                    <button class="btn btn-sm btn-danger" onclick="PreguntasManager.eliminarPregunta(${pregunta.id})" title="Eliminar pregunta">
                        <i class="fas fa-trash"></i>
                    </button>
                </td>
            `;
            tbody.appendChild(tr);
        });
        
        // Restaurar posición del scroll
        setTimeout(() => {
            window.scrollTo({ top: this.lastScrollY || scrollPosition || 0, behavior: 'auto' });
        }, 0);

        aplicarColumnasPreguntas();

        if (typeof SyncMonitor !== 'undefined') {
            SyncMonitor.resetFromVisible(this.preguntas.map(p => ({
                entityType: 'PREGUNTA',
                entityId: p.id,
                version: p.version || 0,
                label: `Pregunta ${p.id}`
            })));
        }
    },

    // Convertir URLs en enlaces clicables, manteniendo texto no-URL intacto
    linkify(textoFuentes) {
        try {
            if (!textoFuentes || typeof textoFuentes !== 'string') return '';
            const urlRegex = /((https?:\/\/|www\.)[^\s<>"'\)]+)(?![^<]*>)/gi;
            return textoFuentes.replace(urlRegex, (urlMatch) => {
                let href = urlMatch;
                if (href.toLowerCase().startsWith('www.')) {
                    href = 'https://' + href;
                }
                const hrefSafe = href.replace(/"/g, '&quot;');
                // Evitar que el clic/doble-clic sobre el enlace dispare la edición inline
                return `<a href="${hrefSafe}" target="_blank" rel="noopener noreferrer" onclick="event.stopPropagation();" ondblclick="event.stopPropagation();">${urlMatch}</a>`;
            });
        } catch (e) {
            console.warn('linkify error:', e);
            return textoFuentes || '';
        }
    },

    async filtrarPreguntas() {
        if (this.cargando) {
            return;
        }

        if (this.modoDestacado) {
            this.modoDestacado = false;
            this.ocultarAvisoDestacado();
            this.limpiarIdUrl();
        }

        try {
            this.cargando = true;
            this.mostrarEstadoCarga();

            const filtros = this.leerFiltrosDesdeDom();
            this.filtros = filtros;

            if (!this.tieneFiltrosActivos(filtros)) {
                this.cargando = false;
                this.ocultarEstadoCarga();
                await this.cargarPreguntas(true);
                return;
            }

            this.paginaActual = 0;
            const params = this.construirParamsFiltrar(filtros, 0);
            console.log('🔍 [FILTRAR] Parámetros:', params.toString());

            const response = await fetch(`/api/preguntas/filtrar?${params.toString()}`, {
                headers: authManager.getAuthHeaders()
            });

            if (!response.ok) {
                throw new Error('Error al filtrar preguntas');
            }

            const responseData = await response.json();
            console.log('🔍 [FILTRAR] Respuesta:', responseData.totalElements, 'resultados');

            if (responseData.content && Array.isArray(responseData.content)) {
                this.preguntas = responseData.content;
                this.totalPreguntas = responseData.totalElements || 0;
                this.totalPaginas = responseData.totalPages || 1;
                this.paginaActual = responseData.number ?? 0;
            } else {
                this.preguntas = Array.isArray(responseData) ? responseData : [];
                this.totalPreguntas = this.preguntas.length;
                this.totalPaginas = 1;
                this.paginaActual = 0;
            }

            this.mostrarPreguntas();
            this.actualizarPaginacion();

        } catch (error) {
            console.error('Error al filtrar preguntas:', error);
            Toastify({
                text: `Error al filtrar: ${error.message}`,
                duration: 3000,
                close: true,
                gravity: 'top',
                position: 'right',
                style: { background: 'linear-gradient(to right, #ff0000, #cc0000)' },
            }).showToast();
        } finally {
            this.cargando = false;
            this.ocultarEstadoCarga();
        }
    },

    filtrarPreguntasClientSide() {
        const estado = document.getElementById('filtro-estado')?.value || '';
        const nivel = document.getElementById('filtro-nivel')?.value || '';
        const tematica = document.getElementById('filtro-tematica')?.value.toLowerCase() || '';
        const subtema = document.getElementById('filtro-subtema')?.value.toLowerCase() || '';
        const pregunta = document.getElementById('filtro-pregunta')?.value.toLowerCase() || '';
        const texto = document.getElementById('filtro-texto')?.value.toLowerCase() || '';
        
        const preguntasFiltradas = this.preguntas.filter(p => {
            const estados = estado ? estado.split(',') : [];
            const coincideEstado = !estado || estados.includes(p.estado);
            const coincideNivel = !nivel || p.nivel === nivel;
            const coincideTematica = !tematica || (p.tematica && p.tematica.toLowerCase().includes(tematica));
            const coincideSubtema = !subtema || (p.subtema && p.subtema.toLowerCase().includes(subtema));
            const coincideTexto = !texto || ((p.pregunta && p.pregunta.toLowerCase().includes(texto)) || (p.respuesta && p.respuesta.toLowerCase().includes(texto)));
            
            return coincideEstado && coincideNivel && coincideTematica && 
                   coincideSubtema && coincideTexto;
        });
        
        // Actualizar preguntas filtradas y mostrar
        this.preguntas = preguntasFiltradas;
        this.mostrarPreguntas();
    },

    // Función para recargar manteniendo los filtros activos
    async recargarConFiltros() {
        try {
            const idUrl = this.obtenerIdDesdeUrl?.() || null;
            if (this.modoDestacado || idUrl != null) {
                const idDestacado = idUrl || (this.preguntas[0] && this.preguntas[0].id);
                if (idDestacado != null) {
                    const ok = await this.irAPreguntaPorId(idDestacado);
                    if (ok) return;
                    this.modoDestacado = false;
                    this.limpiarIdUrl();
                }
            }
            this.filtros = this.leerFiltrosDesdeDom();
            console.log('🔄 [RECARGAR] Filtros activos:', this.filtros);

            if (this.tieneFiltrosActivos(this.filtros)) {
                await this.filtrarPreguntas();
            } else {
                await this.cargarPreguntas(true);
            }
        } catch (error) {
            console.error('❌ [RECARGAR] Error al recargar con filtros:', error);
            await this.cargarPreguntas(true);
        }
    },

    normalizarEnumSnapshot(valor) {
        if (valor == null) return null;
        if (typeof valor === 'string') return valor;
        if (typeof valor === 'object' && valor.name) return valor.name;
        return String(valor);
    },

    buildPayloadCrearDesdeSnapshot(snapshot) {
        const nivel = this.normalizarEnumSnapshot(snapshot?.nivel);
        return {
            nivel: nivel || '_0',
            tematica: snapshot?.tematica || 'General',
            pregunta: snapshot?.pregunta || '',
            respuesta: snapshot?.respuesta || '',
            datosExtra: snapshot?.datosExtra ?? null,
            fuentes: snapshot?.fuentes ?? null,
            subtema: snapshot?.subtema ?? null,
            notasVerificacion: snapshot?.notasVerificacion ?? null,
            notasDireccion: snapshot?.notasDireccion ?? null,
        };
    },

    buildPayloadPutDesdeSnapshot(snapshot, id, version) {
        const nivel = this.normalizarEnumSnapshot(snapshot?.nivel);
        const estado = this.normalizarEnumSnapshot(snapshot?.estado);
        const factor = this.normalizarEnumSnapshot(snapshot?.factor);
        return {
            id,
            version: version ?? snapshot?.version ?? 0,
            tematica: snapshot?.tematica ?? null,
            pregunta: snapshot?.pregunta ?? null,
            respuesta: snapshot?.respuesta ?? null,
            datosExtra: snapshot?.datosExtra ?? null,
            fuentes: snapshot?.fuentes ?? null,
            nivel: nivel ?? null,
            subtema: snapshot?.subtema ?? null,
            autor: snapshot?.autor ?? null,
            notas: snapshot?.notas ?? null,
            factor: factor ?? null,
            notasVerificacion: snapshot?.notasVerificacion ?? null,
            notasDireccion: snapshot?.notasDireccion ?? null,
            verificacion: snapshot?.verificacion ?? null,
            estado: estado ?? null,
        };
    },

    resaltarFilaPregunta(fila) {
        if (!fila) return;
        fila.classList.add('table-warning');
        fila.scrollIntoView({ behavior: 'smooth', block: 'center' });
    },

    async irAPreguntaPorId(idPregunta) {
        if (!idPregunta) return false;

        try {
            const pregunta = await apiManager.get(`/api/preguntas/${idPregunta}`);
            if (!pregunta?.id) return false;

            this.modoDestacado = true;
            this.preguntas = [pregunta];
            this.paginaActual = 0;
            this.totalPaginas = 1;
            this.totalPreguntas = 1;
            this.mostrarAvisoDestacado(idPregunta);
            this.mostrarPreguntas();
            this.actualizarPaginacion();
            const fila = document.querySelector(`#tabla-preguntas tr[data-id='${idPregunta}']`);
            if (fila) this.resaltarFilaPregunta(fila);
            return true;
        } catch (e) {
            console.warn('[PREGUNTAS] No se pudo cargar la pregunta por id:', e);
        }
        return false;
    },

    // Función para cargar los usuarios en el filtro de autoría
    async cargarUsuariosEnFiltro() {
        try {
            const response = await fetch('/api/usuarios', {
                headers: authManager.getAuthHeaders()
            });
            
            if (!response.ok) {
                console.error('Error al cargar usuarios para filtro de autoría');
                return;
            }
            
            const usuarios = await response.json();
            const selectAutoria = document.getElementById('filtro-autoria');
            
            if (!selectAutoria) return;
            
            // Limpiar opciones existentes excepto "Todos"
            selectAutoria.innerHTML = '<option value="">Todos</option>';
            
            // Agregar cada usuario como opción
            usuarios.forEach(usuario => {
                const option = document.createElement('option');
                option.value = usuario.nombre;
                option.textContent = usuario.nombre;
                selectAutoria.appendChild(option);
            });
            
            console.log('✅ [FILTRO] Cargados', usuarios.length, 'usuarios en filtro de autoría');
        } catch (error) {
            console.error('❌ [FILTRO] Error al cargar usuarios:', error);
        }
    },

    validarRequisitosParaVerificar(datos) {
        const faltantes = [];
        if (!datos?.tematica?.trim()) faltantes.push('temática');
        if (!datos?.pregunta?.trim()) faltantes.push('pregunta');
        if (!datos?.respuesta?.trim()) faltantes.push('respuesta');
        if (!datos?.fuentes?.trim()) faltantes.push('fuente');
        if (faltantes.length) {
            throw new Error(`Para pasar a "para verificar" son obligatorios: ${faltantes.join(', ')}`);
        }
    },

    firmaPayloadPregunta(preguntaData, editId) {
        return `${editId || 'new'}::${JSON.stringify(preguntaData)}`;
    },

    mostrarToastExitoGuardado(mensaje, clave) {
        const ahora = Date.now();
        if (clave && clave === this._ultimoToastExitoKey && (ahora - this._ultimoToastExitoAt) < 2500) {
            return;
        }
        this._ultimoToastExitoKey = clave || null;
        this._ultimoToastExitoAt = ahora;
        Utils.mostrarToastExito(mensaje);
    },

    esErrorSoloLock(error) {
        const msg = String(error?.message || error || '').toLowerCase();
        if (!msg) return false;
        return msg.includes('edit-lock')
            || msg.includes('edit lock')
            || msg.includes('bloqueo')
            || msg.includes('está editando')
            || msg.includes('esta editando')
            || msg.includes('sesión de edición')
            || msg.includes('sesion de edicion')
            || /\b423\b/.test(msg);
    },

    async crearPregunta(event) {
        event.preventDefault();
        if (this._guardandoPregunta) {
            return;
        }
        const formData = new FormData(event.target);
        const preguntaData = Object.fromEntries(formData.entries());
        
        // Verificar si es edición
        const editId = event.target.dataset.editId;
        const esEdicion = !!editId;
        
        console.log('💾 [GUARDAR] Iniciando guardado...', esEdicion ? 'EDICION' : 'CREACION');
        console.log('💾 [GUARDAR] ID de edición:', editId);
        console.log('💾 [GUARDAR] Datos del formulario inicial:', preguntaData);
        
        // Obtener subtemas seleccionados del picker
        const subtemasSeleccionadosList = SubtemasPicker.getSeleccionados();
        preguntaData.subtema = subtemasSeleccionadosList.join(',');
        console.log('💾 [GUARDAR] Subtemas procesados:', subtemasSeleccionadosList, '→', preguntaData.subtema);
        
        // IMPORTANTE: Verificar explícitamente el estado
        const estadoSelect = document.getElementById('estado-pregunta');
        if (estadoSelect) {
            preguntaData.estado = estadoSelect.value;
            console.log('💾 [GUARDAR] Estado seleccionado del select:', preguntaData.estado);
        } else if (!preguntaData.estado) {
            // Si no hay estado seleccionado (aunque debería haberlo), usar borrador por defecto
            preguntaData.estado = 'borrador';
            console.log('💾 [GUARDAR] Estado no especificado, usando por defecto:', preguntaData.estado);
        }
        
        console.log('💾 [GUARDAR] Datos finales a enviar:', preguntaData);

        const firma = this.firmaPayloadPregunta(preguntaData, editId);
        // Autosave/click-fuera repetido con el mismo payload tras un OK: cierra sin re-PUT ni toast.
        if (esEdicion && firma === this._ultimaFirmaGuardado) {
            PreguntasManager.ocultarModalPregunta();
            delete event.target.dataset.editId;
            return;
        }

        if (preguntaData.estado === 'para_verificar') {
            try {
                this.validarRequisitosParaVerificar(preguntaData);
            } catch (validationError) {
                Toastify({
                    text: validationError.message,
                    duration: 5000,
                    close: true,
                    gravity: 'top',
                    position: 'right',
                    style: { background: 'linear-gradient(to right, #ff9966, #ff5e62)' }
                }).showToast();
                return;
            }
        }

        this._guardandoPregunta = true;
        let guardadoOk = false;
        try {
            if (!authManager.isAuthenticated()) {
                throw new Error('Usuario no autenticado');
            }
            
            let response;
            let guardada = null;
            if (esEdicion) {
                console.log('📤 [GUARDAR] Enviando PUT a /api/preguntas/' + editId);
                guardada = await apiManager.putUndoable(
                    `/api/preguntas/${editId}`,
                    preguntaData,
                    { label: `Editar pregunta ${editId}` }
                );
                response = { ok: true, status: 200, statusText: 'OK' };
                guardadoOk = true;
            } else {
                // Crear nueva pregunta
                console.log('📤 [GUARDAR] Enviando POST a /api/preguntas');
                response = await fetch('/api/preguntas', {
                    method: 'POST',
                    headers: {
                        ...authManager.getAuthHeaders(),
                        'Content-Type': 'application/json'
                    },
                    body: JSON.stringify(preguntaData)
                });
                
                if (!response.ok) {
                    const errorText = await response.text();
                    console.error('❌ [GUARDAR] Error del servidor:', errorText);
                    throw new Error(Utils.mensajeErrorHttp(response.status, Utils.extraerDetalleErrorCuerpo(errorText), 'crear preguntas'));
                }
                guardadoOk = true;
                
                // Registrar undo/redo para creación
                try {
                    const creada = await response.json();
                    guardada = creada;
                    const createdId = creada?.id;
                    if (window.UndoManager && createdId) {
                        // Id mutable: al rehacer se crea una pregunta con id nuevo
                        // y el siguiente undo debe borrar ese id, no el original
                        const estadoUndo = { id: createdId };
                        const undoAction = async () => {
                            const del = await fetch(`/api/preguntas/${estadoUndo.id}`, {
                                method: 'DELETE',
                                headers: authManager.getAuthHeaders()
                            });
                            if (!del.ok) throw new Error('No se pudo deshacer la creación');
                            this.quitarPreguntaDeListado(estadoUndo.id);
                        };
                        const redoAction = async () => {
                            const r = await fetch('/api/preguntas', {
                                method: 'POST',
                                headers: {
                                    ...authManager.getAuthHeaders(),
                                    'Content-Type': 'application/json'
                                },
                                body: JSON.stringify(preguntaData)
                            });
                            if (!r.ok) throw new Error('No se pudo rehacer la creación');
                            const recreada = await r.json();
                            if (recreada?.id) estadoUndo.id = recreada.id;
                            this.pintarPreguntaGuardada(recreada, true);
                        };
                        window.UndoManager.record({
                            do: redoAction,
                            undo: undoAction,
                            label: `Crear pregunta ${createdId}`,
                            skipPageRefresh: true
                        });
                    }
                } catch (e) {
                    console.warn('⚠️ [UNDO] No se pudo registrar undo para creación:', e);
                }
            }
            
            console.log('📥 [GUARDAR] Respuesta del servidor:', response.status, response.statusText);

            this._ultimaFirmaGuardado = firma;
            try {
                this.pintarPreguntaGuardada(guardada, !esEdicion);
            } catch (uiError) {
                // El PUT/POST ya persistió: un fallo de pintado no debe verse como error de guardado.
                console.warn('⚠️ [GUARDAR] Guardado OK pero falló el refresco de UI:', uiError);
            }
            PreguntasManager.ocultarModalPregunta();
            
            this.mostrarToastExitoGuardado(
                esEdicion ? 'Pregunta editada exitosamente' : 'Pregunta creada exitosamente',
                firma
            );
            
            // Limpiar el dataset de edición
            delete event.target.dataset.editId;
            
        } catch (error) {
            if (guardadoOk) {
                // Persistencia OK; un fallo posterior (UI, undo, cierre) no debe alarmar en rojo.
                console.warn('⚠️ [GUARDAR] Post-guardado con persistencia OK:', error);
                this._ultimaFirmaGuardado = firma;
                try { PreguntasManager.ocultarModalPregunta(); } catch (_) {}
                try { delete event.target.dataset.editId; } catch (_) {}
                this.mostrarToastExitoGuardado(
                    esEdicion ? 'Pregunta editada exitosamente' : 'Pregunta creada exitosamente',
                    firma
                );
                return;
            }
            // Fallo solo de lock tras no haber guardado: si el usuario ya tiene el recurso, no bloquear en rojo duro.
            if (this.esErrorSoloLock(error) && esEdicion && EditLockManager?.active
                && Number(EditLockManager.active.entityId) === Number(editId)) {
                console.warn('⚠️ [GUARDAR] Aviso de lock ignorado (sesión propia activa):', error);
                return;
            }
            console.error('Error al procesar pregunta:', error);
            Toastify({
                text: `Error: ${error.message}`,
                duration: 3000,
                close: true,
                gravity: "top",
                position: "right",
                style: {
                    background: "linear-gradient(to right, #ff0000, #cc0000)",
                }
            }).showToast();
        } finally {
            this._guardandoPregunta = false;
        }
    },

    async aplicarFiltros() {
        await this.filtrarPreguntas();
    },

    async aplicarFiltrosConOrden() {
        await this.filtrarPreguntas();
    },

    async setOrden(columna) {
        console.log('🔄 [ORDEN] setOrden llamado con columna:', columna);

        if (typeof isTableResizing === 'function' && isTableResizing('tabla-preguntas-header')) {
            return;
        }

        if (this.cargando) {
            return;
        }

        if (this.orden.columna === columna) {
            this.orden.asc = !this.orden.asc;
        } else {
            this.orden.columna = columna;
            this.orden.asc = true;
        }

        this.paginaActual = 0;
        this.filtros = this.leerFiltrosDesdeDom();

        if (this.tieneFiltrosActivos(this.filtros)) {
            await this.filtrarPreguntas();
        } else {
            await this.cargarPreguntas(true);
        }

        if (typeof actualizarIndicadoresOrdenamientoPreguntas === 'function') {
            actualizarIndicadoresOrdenamientoPreguntas();
        }
    },

    getNivelColor(nivel) {
        const n = Utils.formatearNivel(nivel);
        if (n === '0' || nivel === '_0') return 'text-secondary fw-bold';
        if (['2NLS', '4NLS', '5NLS'].includes(n)) return 'text-danger fw-bold';
        if (['1LS', '3LS', '5LS'].includes(n)) return 'text-success fw-bold';
        return '';
    },

    getEstadoColor(estado) {
        if (estado === 'borrador') return 'bg-secondary text-white';
        if (estado === 'para_verificar') return 'bg-info text-white';
        if (estado === 'verificada') return 'bg-primary text-white';
        if (estado === 'revisar') return 'bg-warning text-dark';
        if (estado === 'corregir') return 'bg-warning text-dark';
        if (estado === 'rechazada') return 'bg-danger text-white';
        if (estado === 'aprobada') return 'bg-success text-white';
        if (estado === 'para_aprobar') return 'bg-info text-white';
        if (estado === 'usada') return 'bg-dark text-white';
        return 'bg-light text-dark';
    },
    
    // Determina qué estados están permitidos según el estado actual
    getEstadosPermitidos(estadoActual) {
        // Siempre incluir el estado actual como primera opción
        const estados = [estadoActual];
        
        // Añadir estados permitidos según el autómata
        switch (estadoActual) {
            case 'borrador':
                estados.push('para_verificar');
                break;
                
            case 'para_verificar':
                estados.push('verificada', 'revisar', 'para_aprobar');
                break;
                
            case 'revisar':
                estados.push('para_verificar', 'para_aprobar', 'rechazada');
                break;
                
            case 'verificada':
                estados.push('para_verificar', 'corregir', 'rechazada', 'aprobada');
                break;
                
            case 'corregir':
                estados.push('para_aprobar', 'para_verificar');
                break;
                
            case 'para_aprobar':
                estados.push('aprobada', 'corregir', 'rechazada', 'para_verificar');
                break;
                
            case 'aprobada':
                estados.push('usada');
                break;
                
            case 'usada':
                estados.push('aprobada');
                break;
                
            case 'rechazada':
                // Estado final, no hay transiciones salientes
                break;
        }
        
        // Si el usuario es admin o dirección, permitir todos los estados (orden del filtro)
        const usuario = JSON.parse(localStorage.getItem('usuario'));
        if (usuario && (usuario.rol === 'ROLE_ADMIN' || usuario.rol === 'ROLE_DIRECCION')) {
            return this.ordenarEstadosPregunta(this.ORDEN_ESTADOS_PREGUNTA);
        }
        
        // Filtrar por rol para mostrar solo transiciones que el usuario puede ejecutar
        if (usuario && usuario.rol) {
            const rol = usuario.rol;
            const puedeTransicionar = (from, to, rol) => {
                switch (rol) {
                    case 'ROLE_GUION':
                    case 'ROLE_VERIFICACION':
                        switch (from) {
                            case 'borrador': return to === 'para_verificar';
                            case 'para_verificar': return to === 'verificada' || to === 'revisar' || to === 'para_aprobar';
                            case 'revisar': return to === 'para_verificar' || to === 'para_aprobar' || to === 'rechazada';
                            case 'corregir': return to === 'para_aprobar' || to === 'para_verificar';
                            case 'verificada': return to === 'para_verificar';
                            default: return false;
                        }
                    case 'ROLE_DIRECCION':
                        switch (from) {
                            case 'para_verificar': return to === 'verificada' || to === 'para_aprobar';
                            case 'verificada': return to === 'corregir' || to === 'rechazada' || to === 'aprobada';
                            case 'para_aprobar': return to === 'aprobada' || to === 'corregir' || to === 'rechazada' || to === 'para_verificar';
                            case 'aprobada': return to === 'usada';
                            case 'usada': return to === 'aprobada';
                            default: return false;
                        }
                    default:
                        return false;
                }
            };

            // Mantener el estado actual como primera opción y filtrar el resto
            const estadosFiltrados = estados.filter((estado, index) => index === 0 || puedeTransicionar(estadoActual, estado, rol));
            return this.ordenarEstadosPregunta(estadosFiltrados);
        }

        return this.ordenarEstadosPregunta(estados);
    },

    restaurarTextoCelda(td, campo, valor) {
        if (campo === 'pregunta' || campo === 'respuesta') {
            const termino = document.getElementById('filtro-texto')?.value || '';
            td.innerHTML = Utils.resaltarCoincidencias(valor ?? '', termino);
            return;
        }
        td.innerHTML = valor ?? '';
    },

    async avisoSiPreguntaBloqueada(id) {
        const response = await fetch(`/api/edit-locks/status?entityType=PREGUNTA&entityId=${id}`, {
            headers: authManager.getAuthHeaders()
        });
        if (!response.ok) {
            throw new Error('No se ha podido comprobar si la pregunta está en uso');
        }
        const estado = await response.json();
        if (!estado || !estado.locked) {
            return null;
        }
        const yo = authManager.currentUser && authManager.currentUser.nombre;
        if (yo && estado.usuarioNombre === yo) {
            return `Ya tienes la pregunta ${id} abierta en otra ventana. Ciérrala antes de editar la celda.`;
        }
        const quien = estado.usuarioNombre || 'Otra persona';
        return `${quien} está editando la pregunta ${id}. Espera un momento.`;
    },

    avisarCeldaBloqueada(mensaje) {
        Toastify({
            text: mensaje,
            duration: 5000,
            close: true,
            gravity: 'top',
            position: 'right',
            style: { background: 'linear-gradient(to right, #ff9966, #ff5e62)' }
        }).showToast();
    },

    async editarCelda(id, campo, td) {
        // Evitar múltiples inputs
        if (td.querySelector('input,select,textarea')) return;
        
        // No permitir editar campos de autoría
        if (campo === 'creacionUsuario' || campo === 'creacionUsuarioNombre') {
            return;
        }
        try {
            const aviso = await this.avisoSiPreguntaBloqueada(id);
            if (aviso) {
                this.avisarCeldaBloqueada(aviso);
                return;
            }
        } catch (error) {
            this.avisarCeldaBloqueada(error.message || 'No se ha podido comprobar si la pregunta está en uso');
            return;
        }
        const valorOriginal = td.innerText;
        let input;
        if (campo === 'nivel') {
            input = document.createElement('select');
            ['_0','_1LS','_2NLS','_3LS','_4NLS','_5LS','_5NLS'].forEach(opt => {
                const option = document.createElement('option');
                option.value = opt;
                option.text = opt === '_0' ? 'Sin nivel (0)' : Utils.formatearNivel(opt);
                if (valorOriginal === opt || valorOriginal === Utils.formatearNivel(opt) || (opt === '_0' && (valorOriginal === '0' || valorOriginal === 'Sin nivel (0)'))) {
                    option.selected = true;
                }
                input.appendChild(option);
            });
        } else if (campo === 'tematica') {
            input = document.createElement('select');
            // Usar temas dinámicos si están disponibles, sino usar lista estática
            const temas = TemasManager.temas.length > 0 ? TemasManager.temas : ['GEOGRAFÍA','HISTORIA','DEPORTES','CIENCIA','ARTE'];
            temas.forEach(opt => {
                const option = document.createElement('option');
                option.value = opt;
                option.text = opt;
                if (valorOriginal === opt) option.selected = true;
                input.appendChild(option);
            });
        } else if (campo === 'subtema') {
            input = document.createElement('select');
            input.multiple = true;
            // Usar subtemas dinámicos si están disponibles, sino usar lista estática
            const subtemas = TemasManager.subtemas.length > 0 ? TemasManager.subtemas : ['GEOGRAFÍA','HISTORIA','DEPORTES','CIENCIA','ARTE'];
            const valoresActuales = valorOriginal.split(',').map(v => v.trim());
            subtemas.forEach(opt => {
                const option = document.createElement('option');
                option.value = opt;
                option.text = opt;
                if (valoresActuales.includes(opt)) option.selected = true;
                input.appendChild(option);
            });
        } else if (campo === 'estado') {
            input = document.createElement('select');
            
            // Obtener la pregunta actual para conocer su estado
            const pregunta = this.preguntas.find(p => p.id === id);
            if (!pregunta) return;
            
            const estadoActual = pregunta.estado;
            const estadosPermitidos = this.getEstadosPermitidos(estadoActual);
            
            // Añadir solo los estados permitidos al select
            estadosPermitidos.forEach(opt => {
                const option = document.createElement('option');
                option.value = opt;
                option.text = this.formatearEstadoPregunta(opt);
                if (valorOriginal === opt) option.selected = true;
                input.appendChild(option);
            });
        } else if (['pregunta', 'respuesta', 'datosExtra', 'fuentes', 'notasVerificacion', 'notasDireccion'].includes(campo)) {
            input = document.createElement('textarea');
            input.rows = 3;
            input.value = valorOriginal;
            input.style.resize = 'both';
            input.style.minWidth = '100%';
            input.style.minHeight = '4em';
        } else {
            input = document.createElement('input');
            input.type = 'text';
            input.value = valorOriginal;
        }
        input.className = 'form-control form-control-sm';
        td.innerHTML = '';
        td.appendChild(input);
        input.focus();
        if (campo === 'subtema') {
            // Guardar solo al perder el foco
            input.onblur = async () => await this.guardarCelda(id, campo, input, td, valorOriginal);
            input.onkeydown = async (e) => {
                if (e.key === 'Escape') {
                    this.restaurarTextoCelda(td, campo, valorOriginal);
                }
            };
        } else {
            input.onblur = async () => await this.guardarCelda(id, campo, input, td, valorOriginal);
            input.onkeydown = async (e) => {
                if (e.key === 'Enter' && input.tagName !== 'TEXTAREA') {
                    input.blur();
                } else if (e.key === 'Escape') {
                    this.restaurarTextoCelda(td, campo, valorOriginal);
                }
            };
        }
    },

    async guardarCelda(id, campo, input, td, valorOriginal) {
        let nuevoValor;
        if (input.tagName === 'SELECT' && input.multiple) {
            nuevoValor = Array.from(input.selectedOptions).map(opt => opt.value).join(',');
        } else if (input.tagName === 'SELECT') {
            nuevoValor = input.value;
        } else {
            nuevoValor = input.value;
        }
        // Permitir guardar aunque el valor original sea vacío o null
        if ((valorOriginal ?? '') === (nuevoValor ?? '')) {
            this.restaurarTextoCelda(td, campo, valorOriginal);
            return;
        }
        try {
            const aviso = await this.avisoSiPreguntaBloqueada(id);
            if (aviso) {
                this.restaurarTextoCelda(td, campo, valorOriginal);
                this.avisarCeldaBloqueada(aviso);
                return;
            }
        } catch (error) {
            this.restaurarTextoCelda(td, campo, valorOriginal);
            this.avisarCeldaBloqueada(error.message || 'No se ha podido comprobar si la pregunta está en uso');
            return;
        }
        
        // CORRECCIÓN: Solo enviar el campo que se está editando
        const update = {};
        update[campo] = nuevoValor;
        const previa = this.preguntas.find(p => p.id === id);
        if (previa && previa.version != null) {
            update.version = previa.version;
        }
        
        console.log('📤 [FRONTEND] Actualizando campo:', campo, '→', nuevoValor);
        
        try {
            let response;
            
            if (campo === 'estado') {
                const prevEstadoObj = this.preguntas.find(p => p.id === id);
                const estadoAnterior = prevEstadoObj ? prevEstadoObj.estado : (valorOriginal || '');
                if (nuevoValor === 'para_verificar') {
                    try {
                        this.validarRequisitosParaVerificar(prevEstadoObj || {});
                    } catch (validationError) {
                        td.innerHTML = `<span class="badge ${this.getEstadoColor(estadoAnterior)}">${estadoAnterior}</span>`;
                        Toastify({
                            text: validationError.message,
                            duration: 5000,
                            close: true,
                            gravity: 'top',
                            position: 'right',
                            style: { background: 'linear-gradient(to right, #ff9966, #ff5e62)' }
                        }).showToast();
                        return;
                    }
                }
                // Usar endpoint especial para cambio de estado
                console.log('📤 [FRONTEND] Enviando cambio de estado a:', `/api/preguntas/${id}/estado?nuevoEstado=${nuevoValor}`);
                response = await fetch(`/api/preguntas/${id}/estado?nuevoEstado=${nuevoValor}`, {
                    method: 'PUT',
                    headers: authManager.getAuthHeaders()
                });
                
                // Verificar si se actualizó correctamente
                if (response.ok) {
                    const preguntaActualizada = await response.json();
                    console.log('✅ [FRONTEND] Estado actualizado:', preguntaActualizada.estado);
                    
                    // Actualizar el valor en la tabla con el estilo correcto
                    const estadoActual = preguntaActualizada.estado;
                    td.innerHTML = `<span class="badge ${this.getEstadoColor(estadoActual)}">${estadoActual}</span>`;
                    
                    // Actualizar la pregunta en la lista local
                    const preguntaIndex = this.preguntas.findIndex(p => p.id === id);
                    if (preguntaIndex !== -1) {
                        this.preguntas[preguntaIndex].estado = estadoActual;
                    }
                    if (window.UndoManager) {
                        const hacer = async () => {
                            const r = await fetch(`/api/preguntas/${id}/estado?nuevoEstado=${nuevoValor}`, { method: 'PUT', headers: authManager.getAuthHeaders() });
                            if (!r.ok) throw new Error('No se pudo rehacer el cambio de estado');
                            this.pintarPreguntaGuardada(await r.json(), false);
                        };
                        const deshacer = async () => {
                            const r = await fetch(`/api/preguntas/${id}/estado?nuevoEstado=${estadoAnterior}`, { method: 'PUT', headers: authManager.getAuthHeaders() });
                            if (!r.ok) throw new Error(await Utils.mensajeDesdeResponse(r, 'deshacer el cambio de estado'));
                            this.pintarPreguntaGuardada(await r.json(), false);
                        };
                        try {
                            window.UndoManager.record({ do: hacer, undo: deshacer, label: `Estado ${estadoAnterior}→${nuevoValor}`, skipPageRefresh: true });
                        } catch (undoErr) {
                            console.warn('⚠️ [FRONTEND] Undo de estado no registrado tras guardado OK:', undoErr);
                        }
                    }
                    try {
                        this.pintarPreguntaGuardada(preguntaActualizada, false);
                    } catch (uiError) {
                        console.warn('⚠️ [FRONTEND] Estado guardado OK pero falló el refresco de UI:', uiError);
                    }
                    return;
                }
            } else {
                response = await fetch(`/api/preguntas/${id}`, {
                    method: 'PUT',
                    headers: authManager.getAuthHeaders(),
                    body: JSON.stringify(update)
                });
            }
            
            if (!response.ok) {
                throw new Error(await Utils.mensajeDesdeResponse(response, 'editar preguntas'));
            }

            const actualizada = await response.json();
            const filaActualizada = actualizada && actualizada.id != null ? actualizada : { ...update, id };

            // Registrar acción de deshacer/rehacer para cualquier campo distinto de 'estado'
            if (campo !== 'estado' && window.UndoManager) {
                const doAction = async () => {
                    const r = await fetch(`/api/preguntas/${id}`, {
                        method: 'PUT',
                        headers: authManager.getAuthHeaders(),
                        body: JSON.stringify({ [campo]: nuevoValor })
                    });
                    if (!r.ok) throw new Error('No se pudo rehacer el cambio');
                    this.pintarPreguntaGuardada(await r.json(), false);
                };
                const undoAction = async () => {
                    const r = await fetch(`/api/preguntas/${id}`, {
                        method: 'PUT',
                        headers: authManager.getAuthHeaders(),
                        body: JSON.stringify({ [campo]: valorOriginal })
                    });
                    if (!r.ok) throw new Error('No se pudo deshacer el cambio');
                    this.pintarPreguntaGuardada(await r.json(), false);
                };
                try {
                    window.UndoManager.record({ do: doAction, undo: undoAction, label: `Actualizar pregunta ${id} - ${campo}`, skipPageRefresh: true });
                } catch (undoErr) {
                    console.warn('⚠️ [FRONTEND] Undo no registrado tras guardado OK:', undoErr);
                }
            }

            try {
                this.pintarPreguntaGuardada(filaActualizada, false);
            } catch (uiError) {
                console.warn('⚠️ [FRONTEND] Celda guardada OK pero falló el refresco de UI:', uiError);
                this.restaurarTextoCelda(td, campo, nuevoValor);
            }
            
        } catch (e) {
            console.error('❌ [FRONTEND] Error:', e.message);
            this.restaurarTextoCelda(td, campo, valorOriginal);
            // Candado de otro usuario al comprobar: aviso naranja, no error rojo de guardado.
            if (this.esErrorSoloLock(e)) {
                this.avisarCeldaBloqueada(e.message);
                return;
            }
            Toastify({
                text: 'Error al guardar: ' + e.message,
                duration: 3000,
                close: true,
                gravity: 'top',
                position: 'right',
                style: { background: 'linear-gradient(to right, #ff0000, #cc0000)' }
            }).showToast();
        }
    },

    mostrarModalPregunta() {
        const el = document.getElementById('modal-pregunta');
        if (!el) return;
        bootstrap.Modal.getOrCreateInstance(el).show();
    },

    ocultarModalPregunta() {
        const el = document.getElementById('modal-pregunta');
        if (!el) return;
        const inst = bootstrap.Modal.getInstance(el);
        if (inst) inst.hide();
    },

    async editarPregunta(id) {
        try {
            await EditLockManager.tryAcquire('PREGUNTA', id);
            console.log('🔍 [EDITAR] Iniciando edición de pregunta ID:', id);
            
            const response = await fetch(`/api/preguntas/${id}`, {
                headers: authManager.getAuthHeaders()
            });
            if (!response.ok) {
                throw new Error('Error al cargar la pregunta');
            }
            const pregunta = await response.json();
            
            console.log('📥 [EDITAR] Pregunta cargada completa:', pregunta);
            console.log('📥 [EDITAR] Estado actual de la pregunta:', pregunta.estado);
            
            // Cambiar título del modal
            document.getElementById('modal-pregunta-titulo').textContent = 'Editar Pregunta';
            
            // CARGAR TEMAS Y SUBTEMAS DINÁMICOS ANTES DE RELLENAR
            // Asegurar que los temas estén cargados
            if (TemasManager.temas.length === 0) {
                console.log('🔄 [EDITAR] Cargando temas dinámicos...');
                await TemasManager.cargarTemas();
            }
            if (TemasManager.subtemas.length === 0) {
                console.log('🔄 [EDITAR] Cargando subtemas dinámicos...');
                await TemasManager.cargarSubtemas();
            }
            
            console.log('📋 [EDITAR] Temas disponibles:', TemasManager.temas);
            console.log('📋 [EDITAR] Subtemas disponibles:', TemasManager.subtemas);
            
            // Inicializar el picker de temática con el valor de la pregunta
            const tematicas = TemasManager.temas.length > 0 ? TemasManager.temas : ['Geografía','Historia','Deportes','Ciencia','Arte'];
            console.log('🎯 [EDITAR] Temática de la pregunta:', pregunta.tematica);
            TematicaPicker.init(tematicas, pregunta.tematica || null);
            console.log('✅ [EDITAR] Temática cargada en picker');
            
            // Inicializar el picker de subtemas con los valores de la pregunta
            const subtemas = TemasManager.subtemas.length > 0 ? TemasManager.subtemas : ['Geografía','Historia','Deportes','Ciencia','Arte'];
            const subtemasSeleccionados = pregunta.subtema
                ? pregunta.subtema.split(',').map(s => s.trim()).filter(Boolean)
                : [];
            console.log('📝 [EDITAR] Subtemas a seleccionar:', subtemasSeleccionados);
            SubtemasPicker.init(subtemas);
            SubtemasPicker.setSeleccionados(subtemasSeleccionados);
            console.log('✅ [EDITAR] Subtemas cargados en picker');
            
            // Rellenar el resto del formulario con los datos de la pregunta
            document.getElementById('nivel-pregunta').value = pregunta.nivel || '';
            document.getElementById('pregunta-pregunta').value = pregunta.pregunta || '';
            document.getElementById('respuesta-pregunta').value = pregunta.respuesta || '';
            document.getElementById('datos-extra-pregunta').value = pregunta.datosExtra || '';
            document.getElementById('fuentes-pregunta').value = pregunta.fuentes || '';
            document.getElementById('notas-verificacion-pregunta').value = pregunta.notasVerificacion || '';
            document.getElementById('notas-direccion-pregunta').value = pregunta.notasDireccion || '';
            
            // Rellenar el select de estado con los estados permitidos
            const selectEstado = document.getElementById('estado-pregunta');
            if (selectEstado) {
                console.log('🎯 [EDITAR] Llenando select de estado. Estado actual:', pregunta.estado);
                selectEstado.innerHTML = '';
                const estadosPermitidos = this.getEstadosPermitidos(pregunta.estado);
                console.log('📝 [EDITAR] Estados permitidos para este estado:', estadosPermitidos);
                
                estadosPermitidos.forEach(estado => {
                    const option = document.createElement('option');
                    option.value = estado;
                    option.text = this.formatearEstadoPregunta(estado);
                    if (pregunta.estado === estado) {
                        option.selected = true;
                        console.log('✅ [EDITAR] Opción seleccionada:', estado);
                    }
                    selectEstado.appendChild(option);
                });
                
                // Verificar que el estado se seleccionó correctamente
                console.log('🔍 [EDITAR] Estado seleccionado en el select:', selectEstado.value);
                console.log('🔍 [EDITAR] ¿Coincide con el estado de la pregunta?', selectEstado.value === pregunta.estado);
            } else {
                console.error('❌ [EDITAR] No se encontró el elemento estado-pregunta');
            }
            
            console.log('📝 [EDITAR] Formulario rellenado. Verificación original:', pregunta.verificacion);
            
            // Guardar el ID para la edición
            const form = document.getElementById('formCrearPregunta');
            form.dataset.editId = id;
            console.log('💾 [EDITAR] ID guardado en el formulario:', form.dataset.editId);
            
            // Mostrar el modal
            PreguntasManager.mostrarModalPregunta();
            EditLockManager.startSession({
                entityType: 'PREGUNTA',
                entityId: id,
                modalSelector: '#modal-pregunta',
                onExpire: async () => {
                    const form = document.getElementById('formCrearPregunta');
                    if (form) {
                        await PreguntasManager.crearPregunta({ preventDefault: () => {}, target: form });
                    }
                }
            });
            
            console.log('✅ [EDITAR] Modal abierto');
            
        } catch (error) {
            console.error('❌ [EDITAR] Error:', error);
            Toastify({
                text: Utils.textoVisible('Error al cargar pregunta: ', error.message),
                duration: 3000,
                close: true,
                gravity: 'top',
                position: 'right',
                style: { background: 'linear-gradient(to right, #ff0000, #cc0000)' }
            }).showToast();
        }
    },

    async eliminarPregunta(id) {
        if (!confirm('¿Seguro que quieres borrar esta pregunta?\n\nPodrás deshacerlo con Ctrl+Z durante la próxima hora.')) return;
        try {
            // El backend registra la operación deshacible y restaura la pregunta
            // con su mismo id al deshacer
            await apiManager.deleteUndoable(`/api/preguntas/${id}`, { label: `Eliminar pregunta ${id}` });
            this.quitarPreguntaDeListado(id);
            Utils.mostrarToastExito('Pregunta eliminada');
        } catch (error) {
            Toastify({
                text: Utils.mensajeErrorApi(error, 'eliminar preguntas'),
                duration: 4000,
                close: true,
                gravity: 'top',
                position: 'right',
                style: { background: 'linear-gradient(to right, #ff0000, #cc0000)' }
            }).showToast();
        }
    },

    async comprobarApariciones() {
        try {
            // Obtener el texto de la respuesta actual
            const respuestaInput = document.getElementById('respuesta-pregunta');
            if (!respuestaInput || !respuestaInput.value.trim()) {
                Toastify({
                    text: 'Ingresa una respuesta para buscar apariciones',
                    duration: 3000,
                    close: true,
                    gravity: 'top',
                    position: 'right',
                    style: { background: 'linear-gradient(to right, #ff9966, #ff5e62)' }
                }).showToast();
                return;
            }
            
            const textoRespuesta = respuestaInput.value.trim();
            console.log('🔍 [APARICIONES] Buscando apariciones para:', textoRespuesta);
            
            // Mostrar modal con indicador de carga
            const modalApariciones = new bootstrap.Modal(document.getElementById('modal-apariciones'));
            modalApariciones.show();
            
            document.getElementById('apariciones-resumen').innerHTML = `
                <i class="fas fa-spinner fa-spin"></i> Buscando apariciones para: <strong>${textoRespuesta}</strong>
            `;
            document.getElementById('tabla-apariciones').innerHTML = '';
            
            // Llamar al endpoint de búsqueda de apariciones
            const response = await fetch(`/api/preguntas/buscar-apariciones?texto=${encodeURIComponent(textoRespuesta)}`, {
                headers: authManager.getAuthHeaders()
            });
            
            if (!response.ok) {
                throw new Error('Error al buscar apariciones');
            }
            
            const resultado = await response.json();
            console.log('✅ [APARICIONES] Resultado:', resultado);
            
            // Actualizar el resumen
            const totalApariciones = resultado.totalApariciones;
            document.getElementById('apariciones-resumen').innerHTML = `
                <i class="fas fa-info-circle"></i> Se encontraron <strong>${totalApariciones}</strong> apariciones para: <strong>${textoRespuesta}</strong>
            `;
            
            // Llenar la tabla con las apariciones
            const tbody = document.getElementById('tabla-apariciones');
            tbody.innerHTML = '';
            
            if (totalApariciones === 0) {
                tbody.innerHTML = `
                    <tr>
                        <td colspan="5" class="text-center">No se encontraron apariciones</td>
                    </tr>
                `;
                return;
            }
            
            resultado.apariciones.forEach(pregunta => {
                const tr = document.createElement('tr');
                tr.setAttribute('data-id', pregunta.id);
                tr.style.cursor = 'pointer';
                tr.title = `Abrir pregunta #${pregunta.id} en pestaña nueva`;
                tr.innerHTML = `
                    <td>${pregunta.id}</td>
                    <td><span class="${this.getNivelColor(pregunta.nivel)}">${Utils.formatearNivel(pregunta.nivel)}</span></td>
                    <td>${this.resaltarTexto(pregunta.pregunta, textoRespuesta)}</td>
                    <td>${this.resaltarTexto(pregunta.respuesta, textoRespuesta)}</td>
                    <td><span class="badge ${this.getEstadoColor(pregunta.estado)}">${pregunta.estado || ''}</span>${pregunta.estadoDisponibilidad ? ` <span class="small text-muted">${pregunta.estadoDisponibilidad}</span>` : ''}</td>
                `;
                tr.addEventListener('click', () => {
                    Utils.abrirEnNuevaPestana(`preguntas.html?id=${pregunta.id}`);
                });
                tbody.appendChild(tr);
            });
            
        } catch (error) {
            console.error('Error al buscar apariciones:', error);
            document.getElementById('apariciones-resumen').innerHTML = `
                <i class="fas fa-exclamation-triangle"></i> No se han podido buscar las apariciones. Inténtalo de nuevo.
            `;
            document.getElementById('apariciones-resumen').className = 'alert alert-danger mb-3';
        }
    },
    
    // Método auxiliar para resaltar el texto buscado
    resaltarTexto(texto, busqueda) {
        if (!texto) return '';
        if (!busqueda) return texto;
        
        const regex = new RegExp(busqueda.replace(/[.*+?^${}()|[\]\\]/g, '\\$&'), 'gi');
        return texto.replace(regex, match => `<mark class="bg-warning">${match}</mark>`);
    },

    limpiarFiltros() {
        if (this.modoDestacado) {
            this.modoDestacado = false;
            this.ocultarAvisoDestacado();
            this.limpiarIdUrl();
        }
        document.getElementById('filtro-estado').value = '';
        document.getElementById('filtro-nivel').value = '';
        document.getElementById('filtro-tematica').value = '';
        document.getElementById('filtro-subtema').value = '';
        document.getElementById('filtro-autoria') && (document.getElementById('filtro-autoria').value = '');
        document.getElementById('filtro-texto') && (document.getElementById('filtro-texto').value = '');
        const tematicaToggle = document.getElementById('filtro-tematica-toggle');
        if (tematicaToggle) tematicaToggle.textContent = 'Todos';
        const subtemaToggle = document.getElementById('filtro-subtema-toggle');
        if (subtemaToggle) subtemaToggle.textContent = 'Todos';
        this.filtros = { tematica: '', nivel: '', estado: '', subtema: '', texto: '', autoria: '' };
        this.cargarPreguntas();
    },

    // Método para buscar apariciones desde la lista de preguntas
    async buscarAparicionesDesdeLista(id) {
        try {
            // Obtener la pregunta actual
            const pregunta = this.preguntas.find(p => p.id === id);
            if (!pregunta || !pregunta.respuesta) {
                Toastify({
                    text: 'No se encontró la respuesta para esta pregunta',
                    duration: 3000,
                    close: true,
                    gravity: 'top',
                    position: 'right',
                    style: { background: 'linear-gradient(to right, #ff9966, #ff5e62)' }
                }).showToast();
                return;
            }
            
            const textoRespuesta = pregunta.respuesta.trim();
            console.log('🔍 [APARICIONES] Buscando apariciones para:', textoRespuesta);
            
            // Mostrar modal con indicador de carga
            const modalApariciones = new bootstrap.Modal(document.getElementById('modal-apariciones'));
            modalApariciones.show();
            
            document.getElementById('apariciones-resumen').innerHTML = `
                <i class="fas fa-spinner fa-spin"></i> Buscando apariciones para: <strong>${textoRespuesta}</strong>
            `;
            document.getElementById('tabla-apariciones').innerHTML = '';
            
            // Llamar al endpoint de búsqueda de apariciones
            const response = await fetch(`/api/preguntas/buscar-apariciones?texto=${encodeURIComponent(textoRespuesta)}`, {
                headers: authManager.getAuthHeaders()
            });
            
            if (!response.ok) {
                throw new Error('Error al buscar apariciones');
            }
            
            const resultado = await response.json();
            console.log('✅ [APARICIONES] Resultado:', resultado);
            
            // Actualizar el resumen
            const totalApariciones = resultado.totalApariciones;
            document.getElementById('apariciones-resumen').innerHTML = `
                <i class="fas fa-info-circle"></i> Se encontraron <strong>${totalApariciones}</strong> apariciones para: <strong>${textoRespuesta}</strong>
            `;
            
            // Llenar la tabla con las apariciones
            const tbody = document.getElementById('tabla-apariciones');
            tbody.innerHTML = '';
            
            if (totalApariciones === 0) {
                tbody.innerHTML = `
                    <tr>
                        <td colspan="5" class="text-center">No se encontraron apariciones</td>
                    </tr>
                `;
                return;
            }
            
            resultado.apariciones.forEach(pregunta => {
                const tr = document.createElement('tr');
                tr.setAttribute('data-id', pregunta.id);
                tr.style.cursor = 'pointer';
                tr.title = `Abrir pregunta #${pregunta.id} en pestaña nueva`;
                tr.innerHTML = `
                    <td>${pregunta.id}</td>
                    <td><span class="${this.getNivelColor(pregunta.nivel)}">${Utils.formatearNivel(pregunta.nivel)}</span></td>
                    <td>${this.resaltarTexto(pregunta.pregunta, textoRespuesta)}</td>
                    <td>${this.resaltarTexto(pregunta.respuesta, textoRespuesta)}</td>
                    <td><span class="badge ${this.getEstadoColor(pregunta.estado)}">${pregunta.estado || ''}</span>${pregunta.estadoDisponibilidad ? ` <span class="small text-muted">${pregunta.estadoDisponibilidad}</span>` : ''}</td>
                `;
                tr.addEventListener('click', () => {
                    Utils.abrirEnNuevaPestana(`preguntas.html?id=${pregunta.id}`);
                });
                tbody.appendChild(tr);
            });
            
        } catch (error) {
            console.error('Error al buscar apariciones:', error);
            document.getElementById('apariciones-resumen').innerHTML = `
                <i class="fas fa-exclamation-triangle"></i> No se han podido buscar las apariciones. Inténtalo de nuevo.
            `;
            document.getElementById('apariciones-resumen').className = 'alert alert-danger mb-3';
        }
    }
};

// Inicialización cuando el documento está listo
const COLUMNAS_PREGUNTAS = [
    { id: 'id', etiqueta: 'ID' },
    { id: 'creacionUsuario', etiqueta: 'Autoría' },
    { id: 'nivel', etiqueta: 'Nivel' },
    { id: 'tematica', etiqueta: 'Temática' },
    { id: 'subtema', etiqueta: 'Subtemas' },
    { id: 'pregunta', etiqueta: 'Pregunta' },
    { id: 'respuesta', etiqueta: 'Respuesta' },
    { id: 'datosExtra', etiqueta: 'Datos extra' },
    { id: 'fuentes', etiqueta: 'Fuentes' },
    { id: 'verificacionUsuario', etiqueta: 'Verificación' },
    { id: 'notasVerificacion', etiqueta: 'Notas de verificación' },
    { id: 'notasDireccion', etiqueta: 'Notas de dirección' },
    { id: 'estado', etiqueta: 'Estado' }
];

let columnasPreguntasVisibles = null;

function claveColumnasPreguntas() {
    try {
        const actual = (typeof authManager !== 'undefined' && authManager && authManager.currentUser)
            ? authManager.currentUser
            : JSON.parse(localStorage.getItem('usuario') || 'null');
        const quien = actual && (actual.id || actual.nombre);
        return `configuracionColumnasPreguntas_${quien || 'anon'}`;
    } catch (e) {
        return 'configuracionColumnasPreguntas_anon';
    }
}

function cargarColumnasPreguntas() {
    columnasPreguntasVisibles = {};
    COLUMNAS_PREGUNTAS.forEach(columna => {
        columnasPreguntasVisibles[columna.id] = true;
    });
    try {
        const guardado = JSON.parse(localStorage.getItem(claveColumnasPreguntas()) || 'null');
        if (!guardado) return;
        COLUMNAS_PREGUNTAS.forEach(columna => {
            if (typeof guardado[columna.id] === 'boolean') {
                columnasPreguntasVisibles[columna.id] = guardado[columna.id];
            }
        });
    } catch (e) {
        // Si el guardado está roto, se quedan todas visibles.
    }
}

function columnaPreguntaVisible(id) {
    if (id === 'acciones') return true;
    if (!columnasPreguntasVisibles) cargarColumnasPreguntas();
    return columnasPreguntasVisibles[id] !== false;
}

function aplicarColumnasPreguntas() {
    if (!columnasPreguntasVisibles) cargarColumnasPreguntas();
    document.querySelectorAll('#tabla-preguntas-header [data-column], #tabla-preguntas-header-floating [data-column], #tabla-preguntas [data-column]').forEach(el => {
        const id = el.getAttribute('data-column');
        el.style.display = columnaPreguntaVisible(id) ? '' : 'none';
    });
}

function pintarListaColumnasPreguntas() {
    const lista = document.getElementById('lista-columnas-preguntas');
    if (!lista) return;
    if (!columnasPreguntasVisibles) cargarColumnasPreguntas();
    lista.innerHTML = COLUMNAS_PREGUNTAS.map(columna => `
        <div class="col-md-6">
            <div class="form-check mb-2">
                <input class="form-check-input" type="checkbox" id="col-pregunta-${columna.id}" ${columnasPreguntasVisibles[columna.id] ? 'checked' : ''}>
                <label class="form-check-label" for="col-pregunta-${columna.id}">${columna.etiqueta}</label>
            </div>
        </div>
    `).join('');
}

window.mostrarColumnasPreguntas = function() {
    pintarListaColumnasPreguntas();
    const modal = bootstrap.Modal.getInstance(document.getElementById('modal-columnas-preguntas'))
        || new bootstrap.Modal(document.getElementById('modal-columnas-preguntas'));
    modal.show();
};

window.marcarTodasColumnasPreguntas = function(visibles) {
    document.querySelectorAll('#lista-columnas-preguntas input[type="checkbox"]').forEach(input => {
        input.checked = !!visibles;
    });
};

window.aplicarColumnasPreguntasDesdeModal = function() {
    if (!columnasPreguntasVisibles) cargarColumnasPreguntas();
    COLUMNAS_PREGUNTAS.forEach(columna => {
        const input = document.getElementById(`col-pregunta-${columna.id}`);
        if (input) columnasPreguntasVisibles[columna.id] = input.checked;
    });
    localStorage.setItem(claveColumnasPreguntas(), JSON.stringify(columnasPreguntasVisibles));
    aplicarColumnasPreguntas();
    const modal = bootstrap.Modal.getInstance(document.getElementById('modal-columnas-preguntas'));
    if (modal) modal.hide();
    if (typeof Utils !== 'undefined') {
        Utils.mostrarToastExito('Columnas guardadas');
    }
};

document.addEventListener('DOMContentLoaded', async () => {
    cargarColumnasPreguntas();
    aplicarColumnasPreguntas();
    const paramsUrl = new URLSearchParams(window.location.search);
    const idDestacadoUrl = paramsUrl.get('id');

    await PreguntasManager.cargarUsuariosEnFiltro();

    if (idDestacadoUrl && /^\d+$/.test(String(idDestacadoUrl).trim())) {
        const ok = await PreguntasManager.irAPreguntaPorId(Number(idDestacadoUrl));
        if (!ok) {
            await PreguntasManager.cargarPreguntas();
        }
        TemasManager.cargarTemas().catch(e => console.warn('[PREGUNTAS] Temas en background:', e));
        TemasManager.cargarSubtemas().catch(e => console.warn('[PREGUNTAS] Subtemas en background:', e));
    } else {
        await PreguntasManager.cargarPreguntas();
        await TemasManager.cargarTemas();
        await TemasManager.cargarSubtemas();
    }
    
    // Añadir eventos de ordenación a las cabeceras
        const headers = [
        { id: 'id', idx: 0 },
        { id: 'creacionUsuario', idx: 1 },
        { id: 'nivel', idx: 2 },
        { id: 'tematica', idx: 3 },
        { id: 'subtema', idx: 4 },
        { id: 'pregunta', idx: 5 },
        { id: 'respuesta', idx: 6 },
        { id: 'datosExtra', idx: 7 },
        { id: 'fuentes', idx: 8 },
        { id: 'verificacionUsuario', idx: 9 },
        { id: 'notasVerificacion', idx: 10 },
        { id: 'notasDireccion', idx: 11 },
        { id: 'estado', idx: 12 }
    ];
    const ths = document.querySelectorAll('table thead th');
    headers.forEach((h, i) => {
        const th = ths[h.idx];
        if (!th) return;

        th.addEventListener('click', (e) => {
            // Verificar si se está redimensionando
            if (typeof isTableResizing === 'function' && isTableResizing('tabla-preguntas-header')) {
                console.log('❌ [ORDEN] Click bloqueado - se está redimensionando');
                e.preventDefault();
                e.stopPropagation();
                return false;
            }
            
            // Verificar si el click fue en la zona de redimensionamiento
            const rect = e.target.getBoundingClientRect();
            const clickX = e.clientX - rect.left;
            const headerWidth = rect.width;
            
            // Si el click está en los últimos 30px (zona de redimensionamiento), no ordenar
            if (clickX > headerWidth - 30) {
                console.log('❌ [ORDEN] Click en zona de redimensionamiento, bloqueando ordenamiento');
                e.preventDefault();
                e.stopPropagation();
                return false;
            }
            
            PreguntasManager.setOrden(h.id);
        });
        th.classList.add('sortable');
        // Importante: no machacar otros estilos inline (anchos del TableResizer)
        th.style.cursor = 'pointer';
    });

    // Filtros (un solo camino: filtrarPreguntas)
    document.getElementById('filtro-estado')?.addEventListener('change', () => PreguntasManager.filtrarPreguntas());
    document.getElementById('filtro-nivel')?.addEventListener('change', () => PreguntasManager.filtrarPreguntas());
    document.getElementById('filtro-autoria')?.addEventListener('change', () => PreguntasManager.filtrarPreguntas());

    let filtroTextoTimeout;
    document.getElementById('filtro-texto')?.addEventListener('input', () => {
        clearTimeout(filtroTextoTimeout);
        filtroTextoTimeout = setTimeout(() => PreguntasManager.filtrarPreguntas(), 400);
    });

    // Event listener para el formulario de crear pregunta (si existe)
    document.querySelector('#formCrearPregunta')?.addEventListener('submit', (e) => PreguntasManager.crearPregunta(e));

    // Auto-scroll por acercar el cursor a los bordes deshabilitado: se usará solo la barra personalizada
});

window.mostrarFormularioPregunta = function() {
    const modal = document.getElementById('modal-pregunta');
    if (modal) {
        document.getElementById('modal-pregunta-titulo').textContent = 'Nueva Pregunta';
        
        // Limpiar formulario
        const form = document.getElementById('formCrearPregunta');
        form.reset();
        delete form.dataset.editId;
        
        // Inicializar el picker de temática para nueva pregunta
        const tematicas = TemasManager.temas.length > 0 ? TemasManager.temas : ['Geografía','Historia','Deportes','Ciencia','Arte'];
        TematicaPicker.init(tematicas);
        // Inicializar el picker de subtemas para nueva pregunta
        const subtemas = TemasManager.subtemas.length > 0 ? TemasManager.subtemas : ['Geografía','Historia','Deportes','Ciencia','Arte'];
        SubtemasPicker.init(subtemas);

        // Inicializar el select de estado con "borrador" por defecto
        const selectEstado = document.getElementById('estado-pregunta');
        if (selectEstado) {
            selectEstado.innerHTML = '';
            // Para una nueva pregunta, solo permitir "borrador" y "para_verificar"
            const estadosPermitidos = PreguntasManager.ordenarEstadosPregunta(['borrador', 'para_verificar']);
            estadosPermitidos.forEach(estado => {
                const opt = document.createElement('option');
                opt.value = estado;
                opt.text = PreguntasManager.formatearEstadoPregunta(estado);
                if (estado === 'borrador') {
                    opt.selected = true;
                }
                selectEstado.appendChild(opt);
            });
        }
        
        PreguntasManager.mostrarModalPregunta();
    } else {
        alert('Funcionalidad de crear pregunta no implementada o modal no encontrado.');
    }
};

window.cambiarPassword = function() {
    document.getElementById('form-cambiar-password').reset();
    const modal = new bootstrap.Modal(document.getElementById('modal-cambiar-password'));
    modal.show();
};

window.limpiarFiltros = function() {
    PreguntasManager.limpiarFiltros();
};

window.filtrarPreguntas = function() {
    PreguntasManager.filtrarPreguntas();
};

// ─── Selector de subtemas con búsqueda y multi-selección ───────────────────
const SubtemasPicker = {
    TAMANO_PAGINA: 10,
    _subtemas: [],
    _seleccionados: [],
    _visibles: 10,

    init(subtemas) {
        this._subtemas = subtemas || [];
        this._seleccionados = [];
        this._visibles = this.TAMANO_PAGINA;
        this._bindEvents();
        this._renderTags();
        this._renderOpciones('');
        const input = document.getElementById('subtemas-busqueda');
        const dropdown = document.getElementById('subtemas-dropdown');
        if (input) input.value = '';
        if (dropdown) dropdown.style.display = 'none';
    },

    _abrir() {
        const dropdown = document.getElementById('subtemas-dropdown');
        if (!dropdown) return;
        const input = document.getElementById('subtemas-busqueda');
        this._renderOpciones(input ? input.value : '');
        dropdown.style.display = 'block';
    },

    _cerrarSiOtroCampo(destino) {
        const picker = document.getElementById('subtemas-picker');
        const dropdown = document.getElementById('subtemas-dropdown');
        if (!dropdown || dropdown.style.display === 'none') return;
        if (picker && picker.contains(destino)) return;
        const otroCampo = destino && destino.closest
            ? destino.closest('input, select, textarea, button')
            : null;
        if (otroCampo) dropdown.style.display = 'none';
    },

    _bindEvents() {
        const input = document.getElementById('subtemas-busqueda');
        const dropdown = document.getElementById('subtemas-dropdown');
        const opciones = document.getElementById('subtemas-opciones');
        const tags = document.getElementById('subtemas-seleccionados');
        if (!input || !dropdown || !opciones) return;

        input.oninput = () => this._abrir();
        input.onfocus = () => this._abrir();

        opciones.onmousedown = (e) => {
            const cargarMas = e.target.closest('[data-cargar-mas-subtemas]');
            if (cargarMas) {
                e.preventDefault();
                e.stopPropagation();
                this._cargarMas();
                return;
            }
            const opcion = e.target.closest('[data-subtema]');
            if (!opcion) return;
            e.preventDefault();
            e.stopPropagation();
            this.toggle(decodeURIComponent(opcion.getAttribute('data-subtema')), opcion);
        };

        if (tags) {
            tags.onmousedown = (e) => {
                const btn = e.target.closest('[data-quitar-subtema]');
                if (!btn) return;
                e.preventDefault();
                e.stopPropagation();
                this.toggle(decodeURIComponent(btn.getAttribute('data-quitar-subtema')));
            };
        }

        if (document._subtemasPickerOutsideHandler) {
            document.removeEventListener('pointerdown', document._subtemasPickerOutsideHandler, true);
            document.removeEventListener('mousedown', document._subtemasPickerOutsideHandler, true);
            document._subtemasPickerOutsideHandler = null;
        }

        document._subtemasPickerFocusHandler && document.removeEventListener('focusin', document._subtemasPickerFocusHandler);
        document._subtemasPickerFocusHandler = (e) => this._cerrarSiOtroCampo(e.target);
        document.addEventListener('focusin', document._subtemasPickerFocusHandler);
    },

    _pintarOpcion(nodo, seleccionado) {
        if (!nodo) return;
        nodo.classList.toggle('selected', seleccionado);
        const icono = nodo.querySelector('i');
        if (icono) {
            icono.className = `fas ${seleccionado ? 'fa-check-square' : 'fa-square'}`;
        }
    },

    _renderOpciones(filtro, resetVisibles = true) {
        const cont = document.getElementById('subtemas-opciones');
        if (!cont) return;
        if (resetVisibles) this._visibles = this.TAMANO_PAGINA;
        const texto = (filtro || '').trim().toLowerCase();
        const todos = this._subtemas.filter(s => s.toLowerCase().includes(texto));
        const filtrados = todos.slice(0, this._visibles);

        if (todos.length === 0) {
            cont.innerHTML = '<div class="px-3 py-2 text-muted small">Sin resultados</div>';
            return;
        }
        const scrollAntes = cont.parentElement ? cont.parentElement.scrollTop : 0;
        cont.innerHTML = filtrados.map(s => {
            const sel = this._seleccionados.includes(s);
            return `<div class="subtemas-picker-opcion px-3 py-1 d-flex align-items-center gap-2${sel ? ' selected' : ''}"
                         style="cursor:pointer;" data-subtema="${encodeURIComponent(s)}">
                        <i class="fas ${sel ? 'fa-check-square' : 'fa-square'}" style="font-size:0.85em; width:14px;"></i>
                        <span>${s}</span>
                    </div>`;
        }).join('');
        if (todos.length > this._visibles) {
            const resto = todos.length - this._visibles;
            cont.innerHTML += `<button type="button" class="btn btn-link btn-sm w-100 text-decoration-none"
                data-cargar-mas-subtemas style="border-top:1px solid #eee;">
                Cargar más (${resto} restantes)
            </button>`;
        }
        if (!resetVisibles && cont.parentElement) {
            cont.parentElement.scrollTop = scrollAntes;
        }
    },

    _cargarMas() {
        this._visibles += this.TAMANO_PAGINA;
        const input = document.getElementById('subtemas-busqueda');
        this._renderOpciones(input ? input.value : '', false);
    },

    _renderTags() {
        const cont = document.getElementById('subtemas-seleccionados');
        if (!cont) return;
        cont.innerHTML = this._seleccionados.map(s => {
            return `<span class="badge bg-primary d-inline-flex align-items-center gap-1" style="font-size:0.82em; padding:4px 8px;">
                        ${s}
                        <button type="button" class="btn-close btn-close-white ms-1"
                                style="font-size:0.6em;" data-quitar-subtema="${encodeURIComponent(s)}"></button>
                    </span>`;
        }).join('');
    },

    toggle(subtema, opcionNodo) {
        const idx = this._seleccionados.indexOf(subtema);
        const ahoraSeleccionado = idx < 0;
        if (ahoraSeleccionado) {
            this._seleccionados.push(subtema);
        } else {
            this._seleccionados.splice(idx, 1);
        }
        this._renderTags();
        const nodo = opcionNodo || document.querySelector(`#subtemas-opciones [data-subtema="${CSS.escape(encodeURIComponent(subtema))}"]`);
        this._pintarOpcion(nodo, ahoraSeleccionado);
        const dropdown = document.getElementById('subtemas-dropdown');
        if (dropdown) dropdown.style.display = 'block';
    },

    getSeleccionados() {
        return [...this._seleccionados];
    },

    setSeleccionados(arr) {
        this._seleccionados = arr ? [...arr] : [];
        this._renderTags();
        const input = document.getElementById('subtemas-busqueda');
        this._renderOpciones(input ? input.value : '');
    }
};

// ─── Selector de temática con búsqueda (selección única) ───────────────────
const TematicaPicker = {
    TAMANO_PAGINA: 10,
    _tematicas: [],
    _seleccionada: null,
    _visibles: 10,

    init(tematicas, valorInicial = null) {
        this._tematicas = tematicas || [];
        this._seleccionada = valorInicial || null;
        this._visibles = this.TAMANO_PAGINA;
        this._bindEvents();
        this._renderTag();
        this._renderOpciones('');
        const input = document.getElementById('tematica-busqueda');
        const dropdown = document.getElementById('tematica-dropdown');
        if (input) input.value = '';
        if (dropdown) dropdown.style.display = 'none';
        this._updateHidden();
    },

    _bindEvents() {
        const input = document.getElementById('tematica-busqueda');
        const dropdown = document.getElementById('tematica-dropdown');
        const opciones = document.getElementById('tematica-opciones');
        if (!input || !dropdown) return;

        input.oninput = () => {
            this._renderOpciones(input.value);
            dropdown.style.display = 'block';
        };
        input.onfocus = () => {
            this._renderOpciones(input.value);
            dropdown.style.display = 'block';
        };

        if (opciones) {
            opciones.onmousedown = (e) => {
                const cargarMas = e.target.closest('[data-cargar-mas-tematica]');
                if (!cargarMas) return;
                e.preventDefault();
                e.stopPropagation();
                this._cargarMas();
            };
        }

        document._tematicaPickerOutsideHandler && document.removeEventListener('mousedown', document._tematicaPickerOutsideHandler);
        document._tematicaPickerOutsideHandler = (e) => {
            if (!input.contains(e.target) && !dropdown.contains(e.target)) {
                dropdown.style.display = 'none';
            }
        };
        document.addEventListener('mousedown', document._tematicaPickerOutsideHandler);
    },

    _renderOpciones(filtro, resetVisibles = true) {
        const cont = document.getElementById('tematica-opciones');
        if (!cont) return;
        if (resetVisibles) this._visibles = this.TAMANO_PAGINA;
        const texto = (filtro || '').trim().toLowerCase();
        const todos = this._tematicas.filter(t => t.toLowerCase().includes(texto));
        const filtrados = todos.slice(0, this._visibles);

        if (todos.length === 0) {
            cont.innerHTML = '<div class="px-3 py-2 text-muted small">Sin resultados</div>';
            return;
        }
        const scrollAntes = cont.parentElement ? cont.parentElement.scrollTop : 0;
        cont.innerHTML = filtrados.map(t => {
            const sel = this._seleccionada === t;
            const tEsc = t.replace(/\\/g, '\\\\').replace(/'/g, "\\'");
            return `<div class="subtemas-picker-opcion px-3 py-1 d-flex align-items-center gap-2${sel ? ' selected' : ''}"
                         style="cursor:pointer;" onmousedown="event.preventDefault(); TematicaPicker.seleccionar('${tEsc}')">
                        <i class="fas ${sel ? 'fa-dot-circle' : 'fa-circle'}" style="font-size:0.85em; width:14px;"></i>
                        <span>${t}</span>
                    </div>`;
        }).join('');
        if (todos.length > this._visibles) {
            const resto = todos.length - this._visibles;
            cont.innerHTML += `<button type="button" class="btn btn-link btn-sm w-100 text-decoration-none"
                data-cargar-mas-tematica style="border-top:1px solid #eee;">
                Cargar más (${resto} restantes)
            </button>`;
        }
        if (!resetVisibles && cont.parentElement) {
            cont.parentElement.scrollTop = scrollAntes;
        }
    },

    _cargarMas() {
        this._visibles += this.TAMANO_PAGINA;
        const input = document.getElementById('tematica-busqueda');
        this._renderOpciones(input ? input.value : '', false);
    },

    _renderTag() {
        const cont = document.getElementById('tematica-seleccionada');
        if (!cont) return;
        if (this._seleccionada) {
            const tEsc = this._seleccionada.replace(/\\/g, '\\\\').replace(/'/g, "\\'");
            cont.innerHTML = `<span class="badge bg-success d-inline-flex align-items-center gap-1" style="font-size:0.82em; padding:4px 8px;">
                                  ${this._seleccionada}
                                  <button type="button" class="btn-close btn-close-white ms-1"
                                          style="font-size:0.6em;" onmousedown="event.preventDefault(); TematicaPicker.limpiar()"></button>
                              </span>`;
        } else {
            cont.innerHTML = '';
        }
    },

    _updateHidden() {
        const hidden = document.getElementById('tematica-pregunta');
        if (hidden) hidden.value = this._seleccionada || '';
    },

    seleccionar(tematica) {
        this._seleccionada = tematica;
        this._renderTag();
        this._updateHidden();
        const input = document.getElementById('tematica-busqueda');
        const dropdown = document.getElementById('tematica-dropdown');
        if (input) input.value = '';
        this._renderOpciones('');
        if (dropdown) dropdown.style.display = 'none';
    },

    limpiar() {
        this._seleccionada = null;
        this._renderTag();
        this._updateHidden();
        const input = document.getElementById('tematica-busqueda');
        const dropdown = document.getElementById('tematica-dropdown');
        this._renderOpciones('');
        if (input) { input.value = ''; input.focus(); }
        if (dropdown) dropdown.style.display = 'block';
    },

    getSeleccionada() {
        return this._seleccionada;
    }
};

// Gestión de Temas y Subtemas
const TemasManager = {
    temas: [],
    subtemas: [],

    async cargarTemas() {
        try {
            const response = await fetch('/api/temas', {
                headers: authManager.getAuthHeaders()
            });
            if (!response.ok) throw new Error('Error al cargar temas');
            this.temas = await response.json();
            this.mostrarTemas();
        } catch (error) {
            console.error('Error al cargar temas:', error);
            mostrarError('Error al cargar temas: ' + error.message);
        }
    },

    async cargarSubtemas() {
        try {
            const response = await fetch('/api/temas/subtemas', {
                headers: authManager.getAuthHeaders()
            });
            if (!response.ok) throw new Error('Error al cargar subtemas');
            this.subtemas = await response.json();
            this.mostrarSubtemas();
        } catch (error) {
            console.error('Error al cargar subtemas:', error);
            mostrarError('Error al cargar subtemas: ' + error.message);
        }
    },

    async cargarEstadisticas() {
        try {
            const response = await fetch('/api/temas/estadisticas', {
                headers: authManager.getAuthHeaders()
            });
            if (!response.ok) throw new Error('Error al cargar estadísticas');
            const stats = await response.json();
            
            // Actualizar contadores en ambos modales
            document.getElementById('total-temas').textContent = stats.totalTemas;
            document.getElementById('total-subtemas').textContent = stats.totalSubtemas;
            document.getElementById('total-temas-sub').textContent = stats.totalTemas;
            document.getElementById('total-subtemas-sub').textContent = stats.totalSubtemas;
        } catch (error) {
            console.error('Error al cargar estadísticas:', error);
        }
    },

    mostrarTemas() {
        const tbody = document.getElementById('lista-temas');
        if (!tbody) return;
        
        tbody.innerHTML = '';
        this.temas.forEach((tema, index) => {
            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td>${index + 1}</td>
                <td>${tema}</td>
                <td>
                    <button class="btn btn-sm btn-danger" onclick="TemasManager.eliminarTema('${tema}')">
                        <i class="fas fa-trash"></i> Eliminar
                    </button>
                </td>
            `;
            tbody.appendChild(tr);
        });

        if (typeof FiltroBuscable !== 'undefined') {
            FiltroBuscable.init({
                hiddenId: 'filtro-tematica',
                toggleId: 'filtro-tematica-toggle',
                searchId: 'filtro-tematica-search',
                optionsId: 'filtro-tematica-options',
                items: this.temas,
                emptyLabel: 'Todos',
                onChange: () => { if (typeof filtrarPreguntas === 'function') filtrarPreguntas(); }
            });
        }
    },

    mostrarSubtemas() {
        const tbody = document.getElementById('lista-subtemas');
        if (!tbody) return;
        
        tbody.innerHTML = '';
        this.subtemas.forEach((subtema, index) => {
            const tr = document.createElement('tr');
            tr.innerHTML = `
                <td>${index + 1}</td>
                <td>${subtema}</td>
                <td>
                    <button class="btn btn-sm btn-danger" onclick="TemasManager.eliminarSubtema('${subtema}')">
                        <i class="fas fa-trash"></i> Eliminar
                    </button>
                </td>
            `;
            tbody.appendChild(tr);
        });

        if (typeof FiltroBuscable !== 'undefined') {
            FiltroBuscable.init({
                hiddenId: 'filtro-subtema',
                toggleId: 'filtro-subtema-toggle',
                searchId: 'filtro-subtema-search',
                optionsId: 'filtro-subtema-options',
                items: this.subtemas,
                emptyLabel: 'Todos',
                onChange: () => { if (typeof filtrarPreguntas === 'function') filtrarPreguntas(); }
            });
        }
    },

    async añadirTema(nombreTema) {
        try {
            const result = await apiManager.postUndoableBackend('/api/temas', { tema: nombreTema }, {
                label: `Añadir temática ${nombreTema}`
            });
            mostrarExito(result.mensaje);
            
            // Recargar datos
            await this.cargarTemas();
            await this.cargarEstadisticas();
            
            // Limpiar formulario
            document.getElementById('nuevo-tema').value = '';
            
        } catch (error) {
            mostrarError('Error al añadir tema: ' + error.message);
        }
    },

    async añadirSubtema(nombreSubtema) {
        try {
            const result = await apiManager.postUndoableBackend('/api/temas/subtemas', { subtema: nombreSubtema }, {
                label: `Añadir subtema ${nombreSubtema}`
            });
            mostrarExito(result.mensaje);
            
            // Recargar datos
            await this.cargarSubtemas();
            await this.cargarEstadisticas();
            
            // Limpiar formulario
            document.getElementById('nuevo-subtema').value = '';
            
        } catch (error) {
            mostrarError('Error al añadir subtema: ' + error.message);
        }
    },

    async eliminarTema(nombreTema) {
        if (!confirm(`¿Estás seguro de que quieres eliminar el tema "${nombreTema}"?\n\nPodrás deshacerlo con Ctrl+Z durante la próxima hora.`)) {
            return;
        }

        try {
            const result = await apiManager.deleteUndoable(`/api/temas/${encodeURIComponent(nombreTema)}`, {
                label: `Eliminar temática ${nombreTema}`
            });
            mostrarExito(result?.mensaje || 'Tema eliminado correctamente');
            
            // Recargar datos
            await this.cargarTemas();
            await this.cargarEstadisticas();
            
        } catch (error) {
            mostrarError('Error al eliminar tema: ' + error.message);
        }
    },

    async eliminarSubtema(nombreSubtema) {
        if (!confirm(`¿Estás seguro de que quieres eliminar el subtema "${nombreSubtema}"?\n\nPodrás deshacerlo con Ctrl+Z durante la próxima hora.`)) {
            return;
        }

        try {
            const result = await apiManager.deleteUndoable(`/api/temas/subtemas/${encodeURIComponent(nombreSubtema)}`, {
                label: `Eliminar subtema ${nombreSubtema}`
            });
            mostrarExito(result?.mensaje || 'Subtema eliminado correctamente');
            
            // Recargar datos
            await this.cargarSubtemas();
            await this.cargarEstadisticas();
            
        } catch (error) {
            mostrarError('Error al eliminar subtema: ' + error.message);
        }
    }
};

// Funciones globales para los botones
window.mostrarGestionTemasSubtemas = function() {
    const modal = new bootstrap.Modal(document.getElementById('modal-gestion-temas-subtemas'));
    modal.show();
    TemasManager.cargarTemas();
    TemasManager.cargarSubtemas();
    TemasManager.cargarEstadisticas();
};

// Event listeners para los formularios
document.addEventListener('DOMContentLoaded', function() {
    // Formulario añadir tema
    document.getElementById('form-añadir-tema')?.addEventListener('submit', function(e) {
        e.preventDefault();
        const nombreTema = document.getElementById('nuevo-tema').value.trim();
        if (nombreTema) {
            TemasManager.añadirTema(nombreTema);
        }
    });

    // Formulario añadir subtema
    document.getElementById('form-añadir-subtema')?.addEventListener('submit', function(e) {
        e.preventDefault();
        const nombreSubtema = document.getElementById('nuevo-subtema').value.trim();
        if (nombreSubtema) {
            TemasManager.añadirSubtema(nombreSubtema);
        }
    });

    // Event listeners para las pestañas
    document.getElementById('temas-tab')?.addEventListener('shown.bs.tab', function() {
        TemasManager.cargarTemas();
    });

    document.getElementById('subtemas-tab')?.addEventListener('shown.bs.tab', function() {
        TemasManager.cargarSubtemas();
    });
    
    // Configurar el desplazamiento automático de la tabla
    setupAutoScroll();
}); 

// Función para configurar el desplazamiento automático de la tabla
function setupAutoScroll() {
    const scrollRightZone = document.getElementById('scroll-right');
    const scrollLeftZone = document.getElementById('scroll-left');
    const tableContainer = document.querySelector('.table-responsive');
    
    if (!scrollRightZone || !scrollLeftZone || !tableContainer) return;
    
    let scrollInterval;
    const scrollSpeed = 10;
    
    // Desplazamiento hacia la derecha
    scrollRightZone.addEventListener('mouseenter', function() {
        scrollInterval = setInterval(function() {
            tableContainer.scrollLeft += scrollSpeed;
        }, 50);
    });
    
    scrollRightZone.addEventListener('mouseleave', function() {
        clearInterval(scrollInterval);
    });
    
    // Desplazamiento hacia la izquierda
    scrollLeftZone.addEventListener('mouseenter', function() {
        scrollInterval = setInterval(function() {
            tableContainer.scrollLeft -= scrollSpeed;
        }, 50);
    });
    
    scrollLeftZone.addEventListener('mouseleave', function() {
        clearInterval(scrollInterval);
    });
}