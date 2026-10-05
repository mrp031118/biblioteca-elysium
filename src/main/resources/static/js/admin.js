// Espacio del Administrador: menú móvil, ventanas de alta/edición, confirmación de eliminación y reglas del formulario de libros
(function () {
    var body = document.body;

    // ---- Menú lateral en pantallas pequeñas ----
    document.querySelectorAll('[data-adm-menu]').forEach(function (b) {
        b.addEventListener('click', function () { body.classList.toggle('adm-menu-abierto'); });
    });
    document.querySelectorAll('[data-adm-cerrar]').forEach(function (b) {
        b.addEventListener('click', function () { body.classList.remove('adm-menu-abierto'); });
    });

    if (!window.bootstrap) return;

    function campos(form, nombre) { return form.querySelectorAll('[name="' + nombre + '"]'); }

    // Deja el formulario en blanco (sin tocar el token CSRF)
    function limpiar(form) {
        Array.prototype.forEach.call(form.elements, function (el) {
            if (!el.name || el.name === '_csrf' || el.type === 'button' || el.type === 'submit') return;
            if (el.type === 'checkbox') el.checked = false;
            else if (el.type === 'radio') el.checked = el.hasAttribute('data-defecto');
            else if (el.tagName === 'SELECT') el.selectedIndex = 0;
            else el.value = '';
        });
    }

    // Rellena el formulario con los data-campo-* del botón (data-campo-editorial-id → campo "editorialId")
    function llenar(form, ds) {
        Object.keys(ds).forEach(function (k) {
            if (k.indexOf('campo') !== 0 || k.length === 5) return;
            var nombre = k.charAt(5).toLowerCase() + k.slice(6);
            var valores = ds[k].split(',');
            campos(form, nombre).forEach(function (el) {
                if (el.type === 'checkbox' || el.type === 'radio') el.checked = valores.indexOf(el.value) !== -1;
                else el.value = ds[k];
            });
        });
    }

    // Reglas del formulario de libros: ISBN obligatorio en físicos, archivo solo en libros en línea
    function reaccionar(form) {
        var f = form.querySelector('input[name="formato"]:checked');
        var fisico = !f || f.value === 'FISICO';
        var isbn = form.querySelector('[name="isbn"]');
        var bloque = form.querySelector('[data-bloque-archivo]');
        var archivo = form.querySelector('[name="archivoUrl"]');
        var etiqueta = form.querySelector('[data-etiqueta-isbn]');
        if (isbn) isbn.required = fisico;
        if (etiqueta) etiqueta.textContent = fisico ? 'ISBN (obligatorio en libros físicos)' : 'ISBN (opcional)';
        if (bloque) { bloque.hidden = fisico; if (archivo) archivo.required = !fisico; }
    }

    document.querySelectorAll('form').forEach(function (form) {
        form.addEventListener('change', function (e) {
            if (e.target.name === 'formato') reaccionar(form);
            // «Autor Anónimo» no se combina con otros autores
            if (e.target.classList && e.target.classList.contains('js-autor') && e.target.checked) {
                var esAnonimo = e.target.hasAttribute('data-anonimo');
                form.querySelectorAll('.js-autor').forEach(function (o) {
                    if (o !== e.target && (esAnonimo || o.hasAttribute('data-anonimo'))) o.checked = false;
                });
            }
        });
        reaccionar(form);
    });

    // ---- Botones "Añadir" y "Editar" ----
    document.querySelectorAll('.js-nuevo, .js-editar').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var modal = document.querySelector(btn.getAttribute('data-modal'));
            var form = modal.querySelector('form');
            var editar = btn.classList.contains('js-editar');
            limpiar(form);
            if (editar) llenar(form, btn.dataset);
            modal.querySelectorAll('[data-modal-titulo]').forEach(function (t) {
                t.textContent = t.getAttribute(editar ? 'data-editar' : 'data-nuevo');
            });
            reaccionar(form);
            bootstrap.Modal.getOrCreateInstance(modal).show();
        });
    });

    // ---- Botón "Eliminar": pide confirmación ----
    document.querySelectorAll('.js-eliminar').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var modal = document.querySelector(btn.getAttribute('data-modal'));
            modal.querySelector('form').action = btn.getAttribute('data-action');
            modal.querySelector('[data-eliminar-nombre]').textContent = btn.getAttribute('data-nombre');
            bootstrap.Modal.getOrCreateInstance(modal).show();
        });
    });

    // ---- Si el servidor devolvió un error, la ventana se reabre sola ----
    document.querySelectorAll('.modal[data-abrir="true"]').forEach(function (m) {
        bootstrap.Modal.getOrCreateInstance(m).show();
    });
})();