// Pantallas de ventanilla: pasar de un campo al siguiente y escanear con la cámara
(function () {

    // 1) Con un lector de código de barras (que "escribe" y pulsa Enter),
    //    Enter en un campo con data-siguiente pasa al campo indicado en vez de enviar el formulario.
    document.querySelectorAll('input[data-siguiente]').forEach(function (campo) {
        campo.addEventListener('keydown', function (e) {
            if (e.key !== 'Enter') return;
            var siguiente = document.getElementById(campo.getAttribute('data-siguiente'));
            if (siguiente && campo.value.trim() !== '') {
                e.preventDefault();
                siguiente.focus();
            }
        });
    });

    // 2) Escáner con la cámara (librería html5-qrcode)
    var modalEl = document.getElementById('modalEscaner');
    var botones = document.querySelectorAll('[data-escanear]');
    if (!modalEl || !botones.length || typeof Html5Qrcode === 'undefined' || typeof bootstrap === 'undefined') {
        return;   // sin librería o sin internet: los botones de cámara siguen ocultos
    }

    botones.forEach(function (b) { b.hidden = false; });

    var modal = new bootstrap.Modal(modalEl);
    var mensaje = document.getElementById('escanerMensaje');
    var textoInicial = mensaje.textContent;
    var destino = null;
    var lector = null;

    botones.forEach(function (boton) {
        boton.addEventListener('click', function () {
            destino = document.getElementById(boton.getAttribute('data-escanear'));
            modal.show();
        });
    });

    modalEl.addEventListener('shown.bs.modal', function () {
        mensaje.textContent = textoInicial;
        lector = new Html5Qrcode('lectorCamara', {
            formatsToSupport: [
                Html5QrcodeSupportedFormats.QR_CODE,
                Html5QrcodeSupportedFormats.CODE_128,
                Html5QrcodeSupportedFormats.CODE_39,
                Html5QrcodeSupportedFormats.EAN_13,
                Html5QrcodeSupportedFormats.EAN_8
            ]
        });
        lector.start(
            { facingMode: 'environment' },
            { fps: 10, qrbox: { width: 260, height: 160 } },
            function (texto) {
                destino.value = texto;
                modal.hide();
                var siguiente = destino.getAttribute('data-siguiente');
                if (siguiente) {
                    document.getElementById(siguiente).focus();
                } else if (destino.form && destino.form.checkValidity()) {
                    destino.form.requestSubmit();
                }
            },
            function () { /* sigue buscando el código */ }
        ).catch(function () {
            mensaje.textContent = 'No se pudo abrir la cámara. Revisa que el navegador tenga permiso para usarla.';
        });
    });

    modalEl.addEventListener('hidden.bs.modal', function () {
        if (!lector) return;
        var actual = lector;
        lector = null;
        actual.stop().then(function () { actual.clear(); }).catch(function () { /* ya estaba detenida */ });
    });
})();

// Pantalla Libros: cambia los campos según el formato, calcula el plazo y muestra la portada elegida
(function () {
    var radios = document.querySelectorAll('input[name="formato"]');
    if (!radios.length) return;

    // Si el servidor devolvió un error, la ventana del formulario se vuelve a abrir sola
    var modalLibro = document.getElementById('modalLibro');
    if (modalLibro && modalLibro.getAttribute('data-abrir') === 'true' && window.bootstrap) {
        bootstrap.Modal.getOrCreateInstance(modalLibro).show();
    }

    var isbn = document.getElementById('isbn');
    var bloqueArchivo = document.getElementById('bloqueArchivo');
    var archivo = document.getElementById('archivo');
    var etiquetaIsbn = document.getElementById('etiquetaIsbn');
    var bloquePlazo = document.getElementById('plazoAyuda');
    var paginas = document.getElementById('paginas');
    var editorialSel = document.getElementById('editorialId');     // selector de editoriales de la base
    var editorialNueva = document.getElementById('editorial');     // nombre de una editorial nueva
    var casillas = document.querySelectorAll('.js-autor');         // autores de la base
    var autores = document.getElementById('autores');              // nombres de autores nuevos
    var filtroAutores = document.getElementById('filtroAutores');
    var portada = document.getElementById('portada');
    var vista = document.getElementById('vistaPortada');

    function aplicarFormato() {
        var sel = document.querySelector('input[name="formato"]:checked');
        var fisico = !sel || sel.value === 'FISICO';
        isbn.required = fisico;
        etiquetaIsbn.textContent = fisico ? 'ISBN (obligatorio en libros físicos)' : 'ISBN (opcional)';
        bloqueArchivo.hidden = fisico;
        archivo.required = !fisico;
        bloquePlazo.hidden = !fisico;
    }

    function aplicarPlazo() {
        var n = parseInt(paginas.value, 10);
        if (!n || n < 1) {
            bloquePlazo.textContent = 'Plazo de préstamo: 7 días (hasta 200 pág.), 14 días (201 a 400) o 21 días (más de 400).';
            return;
        }
        var dias = n <= 200 ? 7 : (n <= 400 ? 14 : 21);
        bloquePlazo.textContent = 'Plazo de préstamo para este libro: ' + dias + ' días.';
    }

    // Editorial: el campo de texto solo aparece al elegir "+ Agregar una editorial nueva…" (valor 0)
    function aplicarEditorial(enfocar) {
        if (!editorialSel || !editorialNueva) return;
        var nueva = editorialSel.value === '0';
        editorialNueva.hidden = !nueva;
        editorialNueva.required = nueva;
        if (!nueva) editorialNueva.value = '';
        else if (enfocar) editorialNueva.focus();
    }

    // «Autor Anónimo» no se combina con otros: al marcarlo se desmarcan y bloquean los demás
    function aplicarAnonimo() {
        var anonimo = false;
        casillas.forEach(function (c) { if (c.dataset.anonimo && c.checked) anonimo = true; });
        casillas.forEach(function (c) {
            if (c.dataset.anonimo) return;
            c.disabled = anonimo;
            if (anonimo) c.checked = false;
        });
        if (autores) {
            autores.disabled = anonimo;
            if (anonimo) autores.value = '';
        }
    }

    // Buscador de la lista de autores: oculta los que no coinciden (sin distinguir mayúsculas ni tildes)
    function sinTildes(t) {
        return t.normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
    }
    function filtrarAutores() {
        var texto = sinTildes(filtroAutores.value.trim());
        var visibles = 0;
        casillas.forEach(function (c) {
            var etiqueta = c.closest('label');
            var coincide = !texto || sinTildes(etiqueta.textContent).indexOf(texto) >= 0 || c.checked;
            etiqueta.hidden = !coincide;
            if (coincide) visibles++;
        });
        var vacio = document.getElementById('autoresSinResultado');
        if (vacio) vacio.hidden = visibles > 0;
    }

    radios.forEach(function (r) { r.addEventListener('change', aplicarFormato); });
    paginas.addEventListener('input', aplicarPlazo);
    if (editorialSel) editorialSel.addEventListener('change', function () { aplicarEditorial(true); });
    casillas.forEach(function (c) { c.addEventListener('change', aplicarAnonimo); });
    if (filtroAutores) filtroAutores.addEventListener('input', filtrarAutores);
    portada.addEventListener('change', function () {
        if (portada.files && portada.files[0]) {
            vista.src = URL.createObjectURL(portada.files[0]);
            vista.style.display = 'block';
        } else {
            vista.style.display = 'none';
        }
    });

    aplicarFormato();
    aplicarPlazo();
    aplicarEditorial(false);
    aplicarAnonimo();
})();