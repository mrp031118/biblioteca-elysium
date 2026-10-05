// Scripts del espacio del lector
(function () {
    var cuerpo = document.body;

    // 1) Menú lateral en pantallas pequeñas
    document.querySelectorAll('[data-menu-abrir]').forEach(function (b) {
        b.addEventListener('click', function () { cuerpo.classList.add('menu-abierto'); });
    });
    document.querySelectorAll('[data-menu-cerrar]').forEach(function (b) {
        b.addEventListener('click', function () { cuerpo.classList.remove('menu-abierto'); });
    });
    document.addEventListener('keydown', function (e) {
        if (e.key === 'Escape') cuerpo.classList.remove('menu-abierto');
    });

    // 2) Cuenta regresiva de 24 h para recoger un libro reservado
    var cuentas = document.querySelectorAll('[data-vence]');

    function dos(n) { return n < 10 ? '0' + n : '' + n; }

    function actualizar() {
        cuentas.forEach(function (el) {
            var resta = new Date(el.getAttribute('data-vence')).getTime() - Date.now();
            if (resta <= 0) { el.textContent = 'Venció'; return; }
            var s = Math.floor(resta / 1000);
            el.textContent = dos(Math.floor(s / 3600)) + ':' + dos(Math.floor((s % 3600) / 60)) + ':' + dos(s % 60);
        });
    }

    if (cuentas.length) {
        actualizar();
        setInterval(actualizar, 1000);
    }
})();