// Pantalla Libros: cambia los campos según el formato, calcula el plazo y muestra la portada elegida
(function () {
    var radios = document.querySelectorAll('input[name="formato"]');
    if (!radios.length) return;

    var isbn = document.getElementById('isbn');
    var bloqueArchivo = document.getElementById('bloqueArchivo');
    var archivo = document.getElementById('archivo');
    var etiquetaIsbn = document.getElementById('etiquetaIsbn');
    var bloquePlazo = document.getElementById('plazoAyuda');
    var paginas = document.getElementById('paginas');
    var anonimo = document.getElementById('anonimo');
    var autores = document.getElementById('autores');
    var portada = document.getElementById('portada');
    var vista = document.getElementById('vistaPortada');

    function aplicarFormato() {
        var sel = document.querySelector('input[name="formato"]:checked');
        var fisico = !sel || sel.value === 'FISICO';
        // En línea: el ISBN se bloquea (no se usa) y la editorial pasa a ser opcional
        isbn.required = fisico;
        isbn.disabled = !fisico;
        if (!fisico) isbn.value = '';
        etiquetaIsbn.textContent = fisico ? 'ISBN (obligatorio en libros físicos)' : 'ISBN (no aplica a libros en línea)';
        var editorial = document.getElementById('editorialId');
        var etqEditorial = document.getElementById('etiquetaEditorial');
        if (editorial) editorial.required = fisico;
        if (etqEditorial) etqEditorial.textContent = fisico ? 'Editorial' : 'Editorial (opcional)';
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

    function aplicarAnonimo() {
        autores.disabled = anonimo.checked;
        autores.required = !anonimo.checked;
        if (anonimo.checked) autores.value = '';
    }

    radios.forEach(function (r) { r.addEventListener('change', aplicarFormato); });
    paginas.addEventListener('input', aplicarPlazo);
    anonimo.addEventListener('change', aplicarAnonimo);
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
    aplicarAnonimo();
})();