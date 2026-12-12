// Si el navegador restaura la página desde el historial (botón "atrás"),
// se recarga: el servidor revisa la sesión y manda al login si ya se cerró.
window.addEventListener('pageshow', function (ev) {
    var nav = performance.getEntriesByType('navigation')[0];
    if (ev.persisted || (nav && nav.type === 'back_forward')) {
        window.location.reload();
    }
});

document.addEventListener('DOMContentLoaded', function () {

    // Los avisos de éxito se ocultan solos
    document.querySelectorAll('.flash[data-auto]').forEach(function (el) {
        setTimeout(function () {
            el.style.transition = 'opacity .5s';
            el.style.opacity = '0';
            setTimeout(function () { el.remove(); }, 500);
        }, 5000);
    });

    // Exige marcar al menos un equipo en los formularios de alquiler
    document.querySelectorAll('.eq-pick').forEach(function (grupo) {
        var cajas = grupo.querySelectorAll('.eq-chk');
        if (!cajas.length) { return; }

        function validar() {
            var alguna = Array.prototype.some.call(cajas, function (c) { return c.checked; });
            cajas[0].setCustomValidity(alguna ? '' : 'Marca al menos un equipo.');
        }

        cajas.forEach(function (c) { c.addEventListener('change', validar); });
        validar();
    });

    var baseEl = document.getElementById('hbBase');
    var base = baseEl ? baseEl.dataset.base : '/alquiler/';

    // Rellena los modales de editar y eliminar con los datos de la tarjeta
    document.addEventListener('click', function (ev) {
        var b = ev.target.closest('[data-accion]');
        if (!b) { return; }
        var d = b.dataset;

        if (d.accion === 'editar') {
            document.getElementById('formEditar').action = base + d.id + '/editar';

            var marcados = (d.equipos || '').split(',');
            document.querySelectorAll('#edEquipos .eq-chk').forEach(function (c) {
                c.checked = marcados.indexOf(c.value) !== -1;
                c.dispatchEvent(new Event('change'));
            });

            var cli = document.getElementById('edCliente');
            if (cli) { cli.value = d.cliente; }
            document.getElementById('edClinica').value = d.clinica;
            document.getElementById('edDoctor').value = d.doctor || '';
            document.getElementById('edPaciente').value = d.paciente || '';
            document.getElementById('edCedula').value = d.cedula || '';
            document.getElementById('edInicio').value = d.inicio;
            document.getElementById('edFin').value = d.fin;
        }
        if (d.accion === 'eliminar') {
            document.getElementById('formEliminar').action = base + d.id + '/eliminar';
            document.getElementById('delNombre').textContent = d.nombre;
        }
    });

    // La fecha final no puede ser menor que la inicial
    document.querySelectorAll('.js-inicio').forEach(function (ini) {
        ini.addEventListener('change', function () {
            var fin = ini.closest('form').querySelector('.js-fin');
            fin.min = ini.value;
            if (fin.value && fin.value < ini.value) { fin.value = ini.value; }
        });
    });

    // Buscador y filtros de las tarjetas de alquiler
    var buscar = document.getElementById('hbBuscar');
    var chips = document.getElementById('hbChips');
    if (buscar && chips) {
        var fase = '';

        function filtrar() {
            var texto = buscar.value.trim().toLowerCase();
            document.querySelectorAll('.hb-item').forEach(function (el) {
                var okFase = fase === '' || el.dataset.fase === fase;
                var okTexto = el.dataset.texto.indexOf(texto) !== -1;
                el.style.display = (okFase && okTexto) ? '' : 'none';
            });
        }

        buscar.addEventListener('input', filtrar);

        chips.addEventListener('click', function (ev) {
            var b = ev.target.closest('.chip');
            if (!b) { return; }
            chips.querySelectorAll('.chip').forEach(function (c) { c.classList.remove('active'); });
            b.classList.add('active');
            fase = b.dataset.f;
            filtrar();
        });
    }
});
/* =========================================================
   Confirmación con el diseño de la app (reemplaza confirm()).
   Uso: <form data-confirmar="Texto" data-confirmar-titulo="¿Seguro?" data-confirmar-boton="Sí">
   ========================================================= */
(function () {
    var modal = null, formPendiente = null;

    function crear() {
        var div = document.createElement('div');
        div.className = 'modal fade';
        div.id = 'hbConfirmar';
        div.tabIndex = -1;
        div.setAttribute('aria-hidden', 'true');
        div.innerHTML =
            '<div class="modal-dialog modal-dialog-centered modal-sm"><div class="modal-content hb-confirm">' +
            '  <div class="hb-confirm-ico"><i class="bi bi-exclamation-triangle"></i></div>' +
            '  <h5 class="hb-confirm-tit"></h5>' +
            '  <p class="hb-confirm-txt"></p>' +
            '  <div class="hb-confirm-acc">' +
            '    <button type="button" class="btn-soft" data-bs-dismiss="modal">Cancelar</button>' +
            '    <button type="button" class="btn btn-danger hb-confirm-ok"></button>' +
            '  </div>' +
            '</div></div>';
        document.body.appendChild(div);
        div.querySelector('.hb-confirm-ok').addEventListener('click', function () {
            var f = formPendiente;
            formPendiente = null;
            modal.hide();
            if (f) { f.dataset.confirmado = '1'; f.requestSubmit ? f.requestSubmit() : f.submit(); }
        });
        modal = new bootstrap.Modal(div);
        return div;
    }

    document.addEventListener('submit', function (ev) {
        var f = ev.target;
        if (!f.matches || !f.matches('form[data-confirmar]')) { return; }
        if (f.dataset.confirmado === '1') { delete f.dataset.confirmado; return; }
        ev.preventDefault();
        var div = document.getElementById('hbConfirmar') || crear();
        // textContent: el texto nunca se interpreta como HTML
        div.querySelector('.hb-confirm-tit').textContent = f.dataset.confirmarTitulo || '¿Estás seguro?';
        div.querySelector('.hb-confirm-txt').textContent = f.dataset.confirmar;
        div.querySelector('.hb-confirm-ok').textContent = f.dataset.confirmarBoton || 'Sí, continuar';
        formPendiente = f;
        modal.show();
    }, true);
})();
