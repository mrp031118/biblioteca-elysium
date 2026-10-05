// Abre sola la ventana de detalle (?ver=ID) y, al cerrarla, quita "ver" de la dirección
(function () {
    if (!window.bootstrap) return;
    document.querySelectorAll('.modal[data-abrir="true"]').forEach(function (el) {
        var modal = bootstrap.Modal.getOrCreateInstance(el);
        el.addEventListener('hidden.bs.modal', function () {
            var url = new URL(window.location.href);
            if (url.searchParams.has('ver')) {
                url.searchParams.delete('ver');
                window.history.replaceState({}, '', url);
            }
        });
        modal.show();
    });
})();