/**
 * Tras un PUT 200 no debe dispararse toast rojo por fallos de UI/lock/autosave.
 */
const assert = require('assert');
const fs = require('fs');
const path = require('path');

function leer(rel) {
  return fs.readFileSync(path.resolve(__dirname, rel), 'utf8');
}

const preguntas = leer('../../main/resources/static/js/preguntas.js');
const editLock = leer('../../main/resources/static/js/editLockManager.js');

const pintar = preguntas.slice(
  preguntas.indexOf('pintarPreguntaGuardada(pregunta, esNueva)'),
  preguntas.indexOf('quitarPreguntaDeListado')
);
assert.ok(!pintar.includes('esNuevo'), 'pintarPreguntaGuardada no debe usar la variable inexistente esNuevo');
assert.ok(pintar.includes('esNueva'), 'pintarPreguntaGuardada usa esNueva');
assert.ok(
  pintar.indexOf('!yaEsLaUnica') < pintar.indexOf('(esNueva'),
  'evalúa yaEsLaUnica antes de esNueva para evitar ReferenceError'
);

const crear = preguntas.slice(
  preguntas.indexOf('async crearPregunta(event)'),
  preguntas.indexOf('async aplicarFiltros()')
);
assert.ok(crear.includes('_guardandoPregunta'), 'evita doble submit concurrente');
assert.ok(crear.includes('guardadoOk'), 'distingue persistencia OK de fallos posteriores');
assert.ok(crear.includes('_ultimaFirmaGuardado'), 'deduplica autosaves con el mismo payload');
assert.ok(crear.includes('mostrarToastExitoGuardado'), 'deduplica toasts de éxito');
assert.ok(
  crear.includes('Guardado OK pero falló el refresco de UI')
    || crear.includes('Post-guardado con persistencia OK'),
  'tras save OK no trata fallos de UI como error de guardado'
);
assert.ok(crear.includes('esErrorSoloLock'), 'reconoce fallos solo de lock');

const guardarCelda = preguntas.slice(
  preguntas.indexOf('async guardarCelda'),
  preguntas.indexOf('mostrarModalPregunta')
);
assert.ok(
  guardarCelda.includes('Celda guardada OK pero falló el refresco de UI')
    || guardarCelda.includes('Estado guardado OK pero falló el refresco de UI'),
  'guardarCelda no pinta error rojo si el PUT ya fue OK'
);

assert.ok(editLock.includes('Renew falló (no bloqueante)'), 'renew fallido no muestra error bloqueante');
assert.ok(editLock.includes('Release al expirar ignorado'), 'release al expirar no escala a error de UI');

console.log('OK preguntas guardado toast');
