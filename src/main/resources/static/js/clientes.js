// Sección Clientes: llena los modales de agregar / editar / eliminar
document.addEventListener('DOMContentLoaded', function () {
    var base = document.getElementById('cliBase').dataset.base;
    var campos = ['nombre', 'nit', 'direccion', 'ciudad', 'telefono', 'email', 'clinica'];

    document.addEventListener('click', function (ev) {
        var b = ev.target.closest('[data-cli]');
        if (!b) { return; }
        var d = b.dataset;
        if (d.cli === 'nuevo' || d.cli === 'editar') {
            var form = document.getElementById('formCliente');
            var nuevo = d.cli === 'nuevo';
            form.reset();
            form.action = nuevo ? base : base + '/' + d.id + '/editar';
            document.getElementById('cliTitulo').textContent = nuevo ? 'Agregar cliente' : 'Editar cliente';
            campos.forEach(function (c) {
                var el = document.getElementById('cli' + c.charAt(0).toUpperCase() + c.slice(1));
                el.value = nuevo ? '' : (d[c] || '');
            });
            document.getElementById('cliQuitarLogoBox').hidden = nuevo || d.logo !== 'true';
        }
        if (d.cli === 'eliminar') {
            document.getElementById('formCliEliminar').action = base + '/' + d.id + '/eliminar';
            document.getElementById('cliDelNombre').textContent = d.nombre;
        }
    });
});
