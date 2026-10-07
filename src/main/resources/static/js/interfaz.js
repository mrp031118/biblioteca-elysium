/* =====================================================================
   INTERFAZ COMÚN (se carga en todas las páginas desde fragments/scripts)
   1. Mensajes emergentes: avisos de la campana y resultados de una acción
   2. Ojo para ver / ocultar la contraseña
   ===================================================================== */
(function () {
    'use strict';

    /* -----------------------------------------------------------------
       1. MENSAJES EMERGENTES
       ----------------------------------------------------------------- */
    var ICONOS = {
        ok: 'bi-check-circle', error: 'bi-exclamation-triangle', aviso: 'bi-exclamation-circle', info: 'bi-bell',
        RESERVA: 'bi-bookmark-check', BLOQUEO: 'bi-clock-history', MULTAS: 'bi-cash-coin', DEVOLUCIONES: 'bi-arrow-return-left'
    };
    var contenedor = null;

    function zona() {
        if (!contenedor) {
            contenedor = document.createElement('div');
            contenedor.className = 'emergentes';
            contenedor.setAttribute('aria-live', 'polite');       // los lectores de pantalla lo anuncian
            document.body.appendChild(contenedor);
        }
        return contenedor;
    }

    function cerrar(caja) {
        if (!caja || caja.dataset.cerrando) { return; }
        caja.dataset.cerrando = 'si';
        caja.classList.add('emergente--sale');
        setTimeout(function () { caja.remove(); }, 260);
    }

    /**
     * Muestra un mensaje emergente.
     *   tipo:     ok | error | aviso | info        (color)
     *   icono:    clase de Bootstrap Icons (opcional)
     *   titulo:   texto en negrita (opcional)
     *   html:     contenido ya armado en el servidor (opcional)   |   detalle: texto simple (opcional)
     *   enlace + textoEnlace: botón para ir a una pantalla (opcional)
     *   segundos: cuánto dura; 0 = se queda hasta que lo cierren
     *   grupo:    etiqueta para poder cerrar varios a la vez (por ejemplo "campana")
     */
    function mostrar(o) {
        var caja = document.createElement('div');
        caja.className = 'emergente emergente--' + (o.tipo || 'info');
        caja.setAttribute('role', o.tipo === 'error' ? 'alert' : 'status');
        if (o.grupo) { caja.dataset.grupo = o.grupo; }

        var icono = document.createElement('span');
        icono.className = 'emergente__icono';
        icono.innerHTML = '<i class="bi ' + (o.icono || ICONOS[o.tipo] || ICONOS.info) + '"></i>';
        caja.appendChild(icono);

        var cuerpo = document.createElement('div');
        cuerpo.className = 'emergente__cuerpo';
        if (o.titulo) {
            var t = document.createElement('p');
            t.className = 'emergente__titulo';
            t.textContent = o.titulo;
            cuerpo.appendChild(t);
        }
        if (o.html) {
            var h = document.createElement('div');
            h.innerHTML = o.html;                                  // viene de la propia página (ya escapado por Thymeleaf)
            cuerpo.appendChild(h);
        }
        if (o.detalle) {
            var d = document.createElement('p');
            d.textContent = o.detalle;
            cuerpo.appendChild(d);
        }
        if (o.enlace) {
            var a = document.createElement('a');
            a.className = 'emergente__enlace';
            a.href = o.enlace;
            a.innerHTML = '<span></span> <i class="bi bi-arrow-right"></i>';
            a.firstChild.textContent = o.textoEnlace || 'Ver';
            cuerpo.appendChild(a);
        }
        caja.appendChild(cuerpo);

        var x = document.createElement('button');
        x.type = 'button';
        x.className = 'emergente__cerrar';
        x.setAttribute('aria-label', 'Cerrar');
        x.innerHTML = '<i class="bi bi-x-lg"></i>';
        x.addEventListener('click', function () { cerrar(caja); });
        caja.appendChild(x);

        var segundos = o.segundos === undefined ? 8 : o.segundos;
        if (segundos > 0) {
            var barra = document.createElement('span');
            barra.className = 'emergente__tiempo';
            barra.style.animationDuration = segundos + 's';
            barra.addEventListener('animationend', function () { cerrar(caja); });   // se pausa al pasar el cursor
            caja.appendChild(barra);
            setTimeout(function () { cerrar(caja); }, (segundos + 30) * 1000);       // respaldo si no hay animaciones
        }

        zona().appendChild(caja);
        return caja;
    }
    window.Emergentes = { mostrar: mostrar };                     // por si otra pantalla quiere usarlo

    /* ---- a) Resultado de una acción: los avisos verdes y rojos que devuelve el servidor ----
       Se toman los de arriba de la página y los que salen dentro de una ventana (formulario con error).
       - Si el mismo texto aparece en los dos sitios, se muestra UNA sola vez.
       - data-fijo: avisos permanentes del estado de la cuenta (no son el resultado de una acción);
         esos se quedan en la página. */
    var yaMostrados = [];
    document.querySelectorAll(
        'main.lcontenido > .lalerta--ok:not([data-fijo]), main.lcontenido > .lalerta--error:not([data-fijo]), ' +
        '.modal .modal-body > .lalerta--ok:not([data-fijo]), .modal .modal-body > .lalerta--error:not([data-fijo])'
    ).forEach(function (alerta) {
        var copia = alerta.cloneNode(true);
        var icono = copia.querySelector(':scope > i');
        if (icono) { icono.remove(); }
        var esError = alerta.classList.contains('lalerta--error');
        var texto = copia.textContent.replace(/\s+/g, ' ').trim();

        alerta.hidden = true;                                       // el original se oculta siempre
        alerta.style.display = 'none';
        if (!texto || yaMostrados.indexOf(texto) >= 0) { return; }  // repetido: ya salió como emergente
        yaMostrados.push(texto);

        mostrar({
            tipo: esError ? 'error' : 'ok',
            html: copia.innerHTML,
            segundos: esError ? 0 : (texto.length > 140 ? 14 : 8)   // los errores se quedan hasta que los cierren
        });
    });

    /* ---- b) Avisos de la campana ---- */
    function leerAvisos() {
        return Array.prototype.map.call(document.querySelectorAll('[data-avisos] > li'), function (li) {
            var tipo = li.dataset.tipo || '';
            return {
                tipo: tipo === 'BLOQUEO' || tipo === 'MULTAS' ? 'aviso' : 'info',
                icono: ICONOS[tipo],
                titulo: li.dataset.titulo || '',
                detalle: li.dataset.detalle || '',
                enlace: li.dataset.enlace || '',
                textoEnlace: li.dataset.textoEnlace || '',
                grupo: 'campana'
            };
        });
    }

    function yaVistos() {
        try { return JSON.parse(sessionStorage.getItem('avisosVistos') || '[]'); } catch (e) { return []; }
    }

    function recordar(lista) {
        try { sessionStorage.setItem('avisosVistos', JSON.stringify(lista)); } catch (e) { /* sin almacenamiento: no pasa nada */ }
    }

    function cerrarCampana() {
        document.querySelectorAll('.emergente[data-grupo="campana"]').forEach(cerrar);
    }

    var avisos = leerAvisos();

    // En el login empieza una sesión nueva: se olvida qué avisos ya se habían mostrado
    if (window.location.pathname.indexOf('/login') >= 0) { recordar([]); }

    // Al entrar: solo los avisos que todavía no se mostraron en esta sesión (para no repetirlos en cada página)
    if (avisos.length) {
        var vistos = yaVistos();
        var nuevos = avisos.filter(function (a) { return vistos.indexOf(a.titulo) < 0; });
        nuevos.forEach(function (a, i) {
            setTimeout(function () { mostrar(Object.assign({ segundos: 10 }, a)); }, 500 + i * 250);
        });
        recordar(avisos.map(function (a) { return a.titulo; }));
    }

    // La campana: vuelve a mostrar TODOS los avisos (o avisa que no hay ninguno)
    document.querySelectorAll('[data-avisos-campana]').forEach(function (campana) {
        campana.addEventListener('click', function (e) {
            e.preventDefault();
            var abiertos = document.querySelectorAll('.emergente[data-grupo="campana"]').length;
            cerrarCampana();
            if (abiertos) { return; }                               // segundo clic: los cierra
            if (!avisos.length) {
                mostrar({ tipo: 'info', icono: 'bi-bell-slash', titulo: 'No tienes avisos nuevos', segundos: 4, grupo: 'campana' });
                return;
            }
            avisos.forEach(function (a) { mostrar(Object.assign({ segundos: 0 }, a)); });
        });
    });

    /* -----------------------------------------------------------------
       2. OJO DE LA CONTRASEÑA
       Se agrega solo a todos los campos de contraseña (login, registro...).
       ----------------------------------------------------------------- */
    document.querySelectorAll('input[type="password"]').forEach(function (campo) {
        if (campo.closest('.clave')) { return; }

        var caja = document.createElement('span');
        caja.className = 'clave';
        campo.parentNode.insertBefore(caja, campo);
        caja.appendChild(campo);

        var ojo = document.createElement('button');
        ojo.type = 'button';                                      // no envía el formulario
        ojo.className = 'clave__ojo';
        ojo.setAttribute('aria-label', 'Mostrar contraseña');
        ojo.setAttribute('aria-pressed', 'false');
        ojo.title = 'Mostrar contraseña';
        ojo.innerHTML = '<i class="bi bi-eye"></i>';
        caja.appendChild(ojo);

        ojo.addEventListener('click', function () {
            var visible = campo.type === 'password';
            campo.type = visible ? 'text' : 'password';
            ojo.firstChild.className = visible ? 'bi bi-eye-slash' : 'bi bi-eye';
            ojo.setAttribute('aria-pressed', String(visible));
            ojo.setAttribute('aria-label', visible ? 'Ocultar contraseña' : 'Mostrar contraseña');
            ojo.title = visible ? 'Ocultar contraseña' : 'Mostrar contraseña';
            campo.focus();
        });

        // Al enviar, vuelve a quedar oculta (para que el navegador la trate como contraseña)
        if (campo.form) {
            campo.form.addEventListener('submit', function () { campo.type = 'password'; });
        }
    });
})();
