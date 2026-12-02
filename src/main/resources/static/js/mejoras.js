/* =====================================================================
   MEJORAS COMUNES (se carga en todas las páginas desde fragments/scripts)
   1. Tarjeta de libro: se abre al hacer clic en cualquier parte (no solo en la flecha)
   2. Búsqueda en vivo: filtra mientras escribes (inputs con data-busqueda-viva)
   3. Filtro de categorías: un desplegable que navega al elegir (select data-navegar)
   4. Campos solo numéricos (data-solo-digitos) e ISBN (data-isbn)
   5. Validación al escribir: borde rojo con aviso / verde con check
   6. Pantalla de carga al enviar un formulario o cambiar de página
   ===================================================================== */
(function () {
    'use strict';

    function normal(texto) {
        return (texto || '').normalize('NFD').replace(/[̀-ͯ]/g, '').toLowerCase().trim();
    }

    /* -----------------------------------------------------------------
       1. TARJETA DE LIBRO COMPLETA CLICABLE
       ----------------------------------------------------------------- */
    document.querySelectorAll('.tarjeta').forEach(function (tarjeta) {
        var ver = tarjeta.querySelector('.tarjeta__ver');
        if (!ver) return;
        tarjeta.classList.add('tarjeta--clicable');
        tarjeta.addEventListener('click', function (e) {
            // El corazón, los botones y los formularios siguen haciendo lo suyo
            if (e.target.closest('a, button, form, input, label, select')) return;
            ver.click();          // en el catálogo del lector abre la ventana; en el público, va al libro
        });
    });

    /* -----------------------------------------------------------------
       2. BÚSQUEDA EN VIVO
       Filtra lo que ya está en la página (tarjetas o filas de la tabla) sin recargar.
       Enter sigue buscando en el servidor como antes.
       ----------------------------------------------------------------- */
    var SELECTOR_ITEMS = '.tarjetas > .tarjeta, .tarjetas > .lfav, .itarjetas > .itarjeta, table.mtabla > tbody > tr';

    document.querySelectorAll('input[data-busqueda-viva]').forEach(function (input) {
        var zona = input.closest('main') || document;
        var items = Array.prototype.slice.call(zona.querySelectorAll(SELECTOR_ITEMS));
        if (!items.length) return;

        var textos = items.map(function (it) { return normal(it.textContent + ' ' + (it.getAttribute('data-buscar') || '')); });
        var contadores = zona.querySelectorAll('[data-contador]');
        var habiaFiltro = normal(input.value) !== '';
        var aviso = document.createElement('p');
        aviso.className = 'busqueda-vacia';
        aviso.hidden = true;
        aviso.innerHTML = '<i class="bi bi-search"></i> No hay coincidencias con lo que escribiste.';
        var ultimo = items[items.length - 1];
        var contenedor = ultimo.closest('table') || ultimo.parentNode;
        contenedor.parentNode.insertBefore(aviso, contenedor.nextSibling);

        var espera = null;
        function filtrar() {
            var q = normal(input.value);
            // Si la página vino ya filtrada por el servidor y se borra todo, se vuelve a cargar la lista completa
            if (q === '' && habiaFiltro) {
                var url = new URL(window.location.href);
                url.searchParams.delete('q');
                window.location.href = url.toString();
                return;
            }
            var palabras = q.split(/\s+/).filter(Boolean);
            var visibles = 0;
            items.forEach(function (it, i) {
                var ok = palabras.every(function (p) { return textos[i].indexOf(p) >= 0; });
                it.style.display = ok ? '' : 'none';
                if (ok) visibles++;
            });
            contadores.forEach(function (c) { c.textContent = visibles; });
            aviso.hidden = visibles > 0;
        }
        input.addEventListener('input', function () {
            clearTimeout(espera);
            espera = setTimeout(filtrar, 120);
        });
    });

    /* -----------------------------------------------------------------
       3. DESPLEGABLE QUE NAVEGA (filtro de categorías)
       ----------------------------------------------------------------- */
    document.querySelectorAll('select[data-navegar]').forEach(function (sel) {
        sel.addEventListener('change', function () {
            if (sel.value) window.location.href = sel.value;
        });
    });

    /* -----------------------------------------------------------------
       4. SOLO NÚMEROS / ISBN
       ----------------------------------------------------------------- */
    document.addEventListener('input', function (e) {
        var el = e.target;
        if (!el.matches) return;
        if (el.matches('[data-solo-digitos]')) {
            var limpio = el.value.replace(/\D+/g, '');
            if (limpio !== el.value) el.value = limpio;
        } else if (el.matches('[data-isbn]')) {
            var isbn = el.value.toUpperCase().replace(/[^0-9X\- ]+/g, '');
            if (isbn !== el.value) el.value = isbn;
        }
    }, true);

    /* -----------------------------------------------------------------
       5. VALIDACIÓN AL ESCRIBIR
       Usa las reglas del propio campo (required, pattern, min, max, type=email...)
       y algunas propias con data-validar = dni | celular | isbn | anio.
       ----------------------------------------------------------------- */
    var REGLAS = {
        dni: function (v) { return /^\d{8}$/.test(v) ? '' : 'El DNI debe tener exactamente 8 dígitos (van ' + v.replace(/\D/g, '').length + ').'; },
        celular: function (v) {
            if (!/^9/.test(v)) return 'El celular debe empezar con 9.';
            return /^9\d{8}$/.test(v) ? '' : 'El celular debe tener 9 dígitos (van ' + v.replace(/\D/g, '').length + ').';
        },
        isbn: function (v) {
            var d = v.toUpperCase().replace(/[^0-9X]/g, '');
            if (/^\d{13}$/.test(d) || /^\d{9}[\dX]$/.test(d)) return '';
            return 'El ISBN debe tener 10 o 13 dígitos (van ' + d.length + ').';
        },
        anio: function (v) {
            var n = parseInt(v, 10), max = new Date().getFullYear();
            return (n >= 1 && n <= max) ? '' : 'El año debe estar entre 1 y ' + max + '.';
        }
    };
    var CAMPOS = 'input.form-control, input.icontrol, select.form-select, select.icontrol, textarea.form-control, textarea.icontrol';

    // El aviso va debajo del campo (o debajo de la caja del "ojo" en las contraseñas)
    function ancla(el) {
        return el.closest('.clave') || el;
    }

    function avisoDe(el) {
        var base = ancla(el);
        var a = base.nextElementSibling;
        if (!a || !a.classList.contains('campo-aviso')) {
            a = document.createElement('p');
            a.className = 'campo-aviso';
            a.setAttribute('aria-live', 'polite');
            base.insertAdjacentElement('afterend', a);
        }
        return a;
    }

    function limpiarEstado(el) {
        el.classList.remove('is-valid', 'is-invalid');
        var a = ancla(el).nextElementSibling;
        if (a && a.classList.contains('campo-aviso')) a.remove();
    }

    function validar(el) {
        if (el.disabled || el.readOnly || el.type === 'search' || el.type === 'file' || el.type === 'hidden') return;
        if (el.closest('[data-sin-validacion]')) return;          // p. ej. el inicio de sesión
        var v = el.value.trim();
        if (v === '' && !el.required) { el.setCustomValidity(''); limpiarEstado(el); return; }

        var regla = REGLAS[el.getAttribute('data-validar')];
        el.setCustomValidity(v !== '' && regla ? regla(v) : '');
        var ok = el.checkValidity();
        var mensaje = ok ? '' : (el.validity.customError ? el.validationMessage
                : (el.validity.valueMissing ? 'Este campo es obligatorio.' : (el.getAttribute('data-error') || el.validationMessage)));

        el.classList.toggle('is-valid', ok);
        el.classList.toggle('is-invalid', !ok);
        var a = avisoDe(el);
        a.className = 'campo-aviso ' + (ok ? 'campo-aviso--ok' : 'campo-aviso--error');
        a.innerHTML = ok ? '<i class="bi bi-check-circle-fill"></i> Correcto'
                         : '<i class="bi bi-exclamation-circle-fill"></i> ' + mensaje.replace(/</g, '&lt;');
        // El error que vino del servidor se oculta cuando la persona corrige el campo
        var delServidor = ancla(el).parentNode.querySelector(':scope > .campo__error');
        if (delServidor) delServidor.hidden = true;
    }

    // Se valida al escribir (solo si el campo ya se tocó) y al salir del campo
    document.addEventListener('input', function (e) {
        if (e.target.matches && e.target.matches(CAMPOS)) {
            e.target.dataset.tocado = 'si';
            validar(e.target);
        }
    });
    document.addEventListener('change', function (e) {
        if (e.target.matches && e.target.matches(CAMPOS)) { e.target.dataset.tocado = 'si'; validar(e.target); }
    });
    document.addEventListener('focusout', function (e) {
        if (e.target.matches && e.target.matches(CAMPOS) && e.target.dataset.tocado) validar(e.target);
    });
    // Al intentar guardar, se marcan todos los campos con problema
    document.addEventListener('invalid', function (e) {
        if (e.target.matches && e.target.matches(CAMPOS)) { e.target.dataset.tocado = 'si'; validar(e.target); }
    }, true);
    // Al abrir "Añadir" o "Editar" en una ventana, se limpian las marcas anteriores
    document.addEventListener('show.bs.modal', function (e) {
        e.target.querySelectorAll(CAMPOS).forEach(function (el) { delete el.dataset.tocado; el.setCustomValidity(''); limpiarEstado(el); });
    });

    /* -----------------------------------------------------------------
       6. PANTALLA DE CARGA
       Aparece si la respuesta tarda (más de 0,3 s), para que no parezca que no pasó nada.
       ----------------------------------------------------------------- */
    var velo = null, temporizador = null;

    function mostrarCarga(texto) {
        clearTimeout(temporizador);
        temporizador = setTimeout(function () {
            if (!velo) {
                velo = document.createElement('div');
                velo.className = 'carga';
                velo.setAttribute('role', 'status');
                velo.innerHTML = '<div class="carga__caja"><span class="carga__giro" aria-hidden="true"></span><p class="carga__texto"></p></div>';
                document.body.appendChild(velo);
            }
            velo.querySelector('.carga__texto').textContent = texto || 'Cargando…';
            velo.classList.add('carga--visible');
        }, 300);
    }

    function ocultarCarga() {
        clearTimeout(temporizador);
        if (velo) velo.classList.remove('carga--visible');
    }

    // Formularios: solo si el envío no lo detuvo otro script (fetch, validaciones...)
    document.addEventListener('submit', function (e) {
        var f = e.target;
        if (e.defaultPrevented || f.hasAttribute('data-sin-carga') || f.target === '_blank') return;
        if ((f.method || 'get').toLowerCase() === 'get' && f.getAttribute('role') === 'search') {
            mostrarCarga('Buscando…');
            return;
        }
        mostrarCarga(f.getAttribute('data-carga-texto') || 'Procesando…');
    });

    // Enlaces a otra página del sistema
    document.addEventListener('click', function (e) {
        if (e.defaultPrevented || e.button !== 0 || e.ctrlKey || e.metaKey || e.shiftKey || e.altKey) return;
        var a = e.target.closest && e.target.closest('a[href]');
        if (!a || a.target === '_blank' || a.hasAttribute('download') || a.hasAttribute('data-bs-toggle')) return;
        var href = a.getAttribute('href');
        if (!href || href.charAt(0) === '#' || href.indexOf('javascript:') === 0 || href.indexOf('mailto:') === 0 || href.indexOf('tel:') === 0) return;
        var url = new URL(a.href, window.location.href);
        if (url.origin !== window.location.origin) return;
        if (url.pathname === window.location.pathname && url.search === window.location.search && url.hash) return;
        if (/\.(pdf|epub)$/i.test(url.pathname) || url.pathname.indexOf('/docs/') === 0) return;   // archivos: no cambia de página
        mostrarCarga('Cargando…');
    });

    // Al volver con el botón "Atrás", el navegador puede mostrar la página guardada: se quita el velo
    window.addEventListener('pageshow', ocultarCarga);
    // Por si una descarga u otra cosa no cambia de página
    window.addEventListener('blur', function () { setTimeout(ocultarCarga, 4000); });
})();
