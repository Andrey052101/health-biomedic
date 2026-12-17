// Inventario: valor de compra y piezas de cada equipo.
document.addEventListener('DOMContentLoaded', function () {
    var base = document.getElementById('eqBase').dataset.base;

    document.addEventListener('click', function (ev) {
        var b = ev.target.closest('[data-eq]');
        if (!b) { return; }
        var d = b.dataset;

        if (d.eq === 'editar') {
            document.getElementById('formInvEditar').action = base + d.id + '/inventario';
            document.getElementById('invNombre').value = d.nombre || '';
            document.getElementById('invSerie').value = d.serie || '';
            document.getElementById('invInvima').value = d.invima || '';
            document.getElementById('invCategoria').value = d.categoria || '';
            document.getElementById('invDescripcion').value = d.descripcion || '';
            var valor = document.getElementById('invValor');   // logística no lo ve
            if (valor) { valor.value = d.valor || ''; }
        }
        if (d.eq === 'piezas') {
            document.getElementById('formPiezas').action = base + d.id + '/piezas';
            document.getElementById('pzNombre').textContent = d.nombre;
            pzFilas.innerHTML = '';
            (d.piezas || '').split(/\r?\n/).forEach(function (linea) {
                if (!linea.trim()) { return; }
                var i = linea.indexOf('|');
                agregarPieza(i < 0 ? '1' : linea.slice(0, i), i < 0 ? linea : linea.slice(i + 1));
            });
            if (!pzFilas.children.length) { agregarPieza('1', ''); }
            contarPiezas();
        }
        if (d.eq === 'eliminar') {
            document.getElementById('formInvEliminar').action = base + d.id + '/eliminar';
            document.getElementById('invDelNombre').textContent = d.nombre;
        }
    });

    // Editor de piezas: filas de cantidad + nombre
    var pzFilas = document.getElementById('pzFilas');
    function agregarPieza(cant, nombre) {
        var fila = document.createElement('div');
        fila.className = 'pz-fila';
        var c = document.createElement('input');
        c.type = 'number'; c.name = 'cantidad'; c.min = '1'; c.max = '9999'; c.value = cant || '1';
        c.className = 'form-control'; c.setAttribute('aria-label', 'Cantidad');
        var n = document.createElement('input');
        n.type = 'text'; n.name = 'pieza'; n.maxLength = 120; n.value = nombre || '';
        n.className = 'form-control'; n.placeholder = 'Ej. Pinza bayoneta'; n.setAttribute('aria-label', 'Pieza');
        var q = document.createElement('button');
        q.type = 'button'; q.className = 'btn-ico borrar'; q.title = 'Quitar';
        q.innerHTML = '<i class="bi bi-x-lg"></i>';
        q.addEventListener('click', function () { fila.remove(); contarPiezas(); });
        c.addEventListener('input', contarPiezas);
        n.addEventListener('input', contarPiezas);
        fila.append(c, n, q);
        pzFilas.appendChild(fila);
        return n;
    }
    function contarPiezas() {
        var tipos = 0, unidades = 0;
        pzFilas.querySelectorAll('.pz-fila').forEach(function (f) {
            if (f.querySelector('[name=pieza]').value.trim()) {
                tipos++;
                unidades += Math.max(1, parseInt(f.querySelector('[name=cantidad]').value, 10) || 1);
            }
        });
        document.getElementById('pzTotal').textContent = tipos ? (tipos + ' tipos de pieza · ' + unidades + ' unidades en total') : '';
    }
    document.getElementById('pzAgregar').addEventListener('click', function () { agregarPieza('1', '').focus(); });

    // Buscador y filtros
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
                || (filtro === 'bodega' && tr.dataset.ocupado === 'false')
                || (filtro === 'fuera' && tr.dataset.ocupado === 'true')
                || (filtro === 'sinvalor' && tr.dataset.sinvalor === 'true');
            var ok = okEstado && tr.dataset.texto.indexOf(texto) !== -1;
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
