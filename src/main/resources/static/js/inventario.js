// Pantalla de inventario (antes estaba dentro de la página).
document.addEventListener('DOMContentLoaded', function () {
    var base = document.getElementById('eqBase').dataset.base;

    // Rellena los modales de editar y eliminar con los datos de la fila
    document.addEventListener('click', function (ev) {
        var b = ev.target.closest('[data-eq]');
        if (!b) { return; }
        var d = b.dataset;

        if (d.eq === 'editar') {
            document.getElementById('formEqEditar').action = base + d.id + '/editar';
            document.getElementById('eqNombre').value = d.nombre || '';
            document.getElementById('eqSerie').value = d.serie || '';
            document.getElementById('eqInvima').value = d.invima || '';
            document.getElementById('eqCategoria').value = d.categoria || '';
            document.getElementById('eqDescripcion').value = d.descripcion || '';
            document.getElementById('eqPrecio').value = d.precio || 0;
        }
        if (d.eq === 'eliminar') {
            document.getElementById('formEqEliminar').action = base + d.id + '/eliminar';
            document.getElementById('eqDelNombre').textContent = d.nombre;
        }
    });

    // Buscador y filtros del inventario
    var buscar = document.getElementById('eqBuscar');
    var chips = document.getElementById('eqChips');
    var filas = document.querySelectorAll('#eqTabla tr.eq-fila');
    var vacio = document.getElementById('eqVacio');
    var filtro = '';

    function filtrar() {
        var texto = buscar.value.trim().toLowerCase();
        var visibles = 0;
        filas.forEach(function (tr) {
            var okEstado = filtro === ''
                || (filtro === 'disp' && tr.dataset.ocupado === 'false')
                || (filtro === 'ocup' && tr.dataset.ocupado === 'true')
                || (filtro === 'sin' && tr.dataset.sintarifa === 'true');
            var okTexto = tr.dataset.texto.indexOf(texto) !== -1;
            var ok = okEstado && okTexto;
            tr.style.display = ok ? '' : 'none';
            if (ok) { visibles++; }
        });
        vacio.style.display = visibles ? 'none' : '';
    }

    buscar.addEventListener('input', filtrar);
    chips.addEventListener('click', function (ev) {
        var b = ev.target.closest('.chip');
        if (!b) { return; }
        chips.querySelectorAll('.chip').forEach(function (c) { c.classList.remove('active'); });
        b.classList.add('active');
        filtro = b.dataset.f;
        filtrar();
    });
});
