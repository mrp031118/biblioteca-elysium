// Animaciones de la biblioteca
(function () {
    var reducirMovimiento = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    var conMouse = window.matchMedia('(hover: hover)').matches;

    // 1) Portadas: se inclinan hacia donde mueves el mouse y brillan
    if (!reducirMovimiento && conMouse) {
        document.querySelectorAll('.tarjeta').forEach(function (tarjeta) {
            var portada = tarjeta.querySelector('.portada');
            if (!portada) return;

            tarjeta.addEventListener('mousemove', function (e) {
                var r = tarjeta.getBoundingClientRect();
                var x = (e.clientX - r.left) / r.width;    // 0 a 1
                var y = (e.clientY - r.top) / r.height;    // 0 a 1
                portada.style.setProperty('--ry', ((x - 0.5) * 18).toFixed(1) + 'deg');
                portada.style.setProperty('--rx', ((0.5 - y) * 14).toFixed(1) + 'deg');

                var p = portada.getBoundingClientRect();
                portada.style.setProperty('--bx', ((e.clientX - p.left) / p.width * 100).toFixed(0) + '%');
                portada.style.setProperty('--by', ((e.clientY - p.top) / p.height * 100).toFixed(0) + '%');
            });

            tarjeta.addEventListener('mouseleave', function () {
                portada.style.removeProperty('--rx');
                portada.style.removeProperty('--ry');
            });
        });
    }

    // 2) Botones: un destello sigue al mouse
    if (!reducirMovimiento && conMouse) {
        document.querySelectorAll('.boton, .btn').forEach(function (boton) {
            boton.addEventListener('mousemove', function (e) {
                var r = boton.getBoundingClientRect();
                boton.style.setProperty('--mx', (e.clientX - r.left) + 'px');
                boton.style.setProperty('--my', (e.clientY - r.top) + 'px');
            });
        });
    }

    // 3) Cifras de la portada: cuentan desde 0 al cargar la página
    if (!reducirMovimiento) {
        document.querySelectorAll('[data-contar]').forEach(function (el) {
            var meta = parseInt(el.getAttribute('data-contar'), 10);
            var duracion = 1400;
            var inicio = null;

            function paso(t) {
                if (inicio === null) inicio = t;
                var avance = Math.min((t - inicio) / duracion, 1);
                var suave = 1 - Math.pow(1 - avance, 3);   // empieza rápido y frena al final
                el.textContent = Math.round(meta * suave);
                if (avance < 1) requestAnimationFrame(paso);
            }
            el.textContent = '0';
            requestAnimationFrame(paso);
        });
    }
})();