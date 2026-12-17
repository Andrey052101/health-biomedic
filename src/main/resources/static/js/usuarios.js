// Pantalla de usuarios (antes estaba dentro de la página).
document.addEventListener('DOMContentLoaded', function () {
    var base = document.getElementById('uBase').dataset.base;

    document.addEventListener('click', function (ev) {
        var b = ev.target.closest('[data-u]');
        if (!b) { return; }
        var d = b.dataset;
        if (d.u === 'editar') {
            document.getElementById('formEditar').action = base + d.id + '/editar';
            document.getElementById('formRol').action = base + d.id + '/rol';
            document.getElementById('uNombre').value = d.nombre || '';
            document.getElementById('uDocumento').value = d.documento || '';
            document.getElementById('uTelefono').value = d.telefono || '';
            document.getElementById('uEmail').value = d.email || '';
            document.getElementById('uRol').value = d.rol;
            var fe = document.getElementById('formEmpresa');
            if (fe) {
                fe.action = base + d.id + '/empresa';
                document.getElementById('uEmpresa').value = d.empresa || '';
                fe.hidden = d.rol !== 'CLIENTE';
            }
        }
        if (d.u === 'clave') {
            document.getElementById('formClave').action = base + d.id + '/clave';
            document.getElementById('uClaveNombre').textContent = d.nombre;
        }
    });

    // Buscador y filtros
    var buscar = document.getElementById('uBuscar');
    var chips = document.getElementById('uChips');
    var filas = document.querySelectorAll('#uTabla tr.u-fila');
    var vacio = document.getElementById('uVacio');
    var filtro = '';

    function filtrar() {
        var texto = buscar.value.trim().toLowerCase();
        var visibles = 0;
        filas.forEach(function (tr) {
            var okFiltro = filtro === '' || tr.dataset.rol === filtro || tr.dataset.estado === filtro;
            var ok = okFiltro && tr.dataset.texto.indexOf(texto) !== -1;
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
