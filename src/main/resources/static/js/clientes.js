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

    // El logo se revisa antes de enviar: si pesa más de 1 MB o no es PNG/JPG, no se envía
    var logo = document.getElementById('cliLogo');
    var aviso = document.getElementById('cliLogoAviso');
    function revisarLogo() {
        var f = logo.files && logo.files[0];
        var msg = '';
        if (f && f.size > 1024 * 1024) { msg = 'El logo pesa ' + (f.size / 1048576).toFixed(1) + ' MB. El máximo es 1 MB: guárdalo más pequeño.'; }
        else if (f && !/^image\/(png|jpeg)$/.test(f.type)) { msg = 'El logo debe ser una imagen PNG o JPG.'; }
        aviso.textContent = msg;
        aviso.hidden = !msg;
        return !msg;
    }
    logo.addEventListener('change', revisarLogo);
    document.getElementById('formCliente').addEventListener('submit', function (ev) {
        if (!revisarLogo()) { ev.preventDefault(); }
    });
    document.getElementById('modalCliente').addEventListener('show.bs.modal', function () {
        aviso.hidden = true;
    });
});
