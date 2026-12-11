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