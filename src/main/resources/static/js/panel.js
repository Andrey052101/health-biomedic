// Si el navegador restaura la página desde el historial (botón "atrás"),
// se recarga: el servidor revisa la sesión y manda al login si ya se cerró.
window.addEventListener('pageshow', function (ev) {
    var nav = performance.getEntriesByType('navigation')[0];
    if (ev.persisted || (nav && nav.type === 'back_forward')) {
        window.location.reload();
    }
});

// El panel "Mi cuenta" se mueve al <body>: dentro de la barra superior (que usa desenfoque) no se vería completo.
(function () {
    var p = document.getElementById('panelCuenta');
    if (p && p.parentElement !== document.body) {
        document.body.appendChild(p);
    }
})();

document.addEventListener('DOMContentLoaded', function () {

    // Selectores que envían su formulario al cambiar (por ejemplo, el mes del tablero)
    document.querySelectorAll('[data-autoenviar]').forEach(function (el) {
        el.addEventListener('change', function () { el.form.submit(); });
    });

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
            var formEd = document.getElementById('formEditar');
            formEd.action = base + d.id + '/editar';
            formEd.dataset.alquiler = d.id;   // para no contarlo como "ocupado" contra sí mismo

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
            document.getElementById('edEps').value = d.eps || '';
            var sel = formEd.querySelector('.js-cliente');
            if (sel) { sel.value = ''; }
            document.getElementById('edInicio').value = d.inicio;
            document.getElementById('edFin').value = d.fin;
            document.getElementById('edFin').dispatchEvent(new Event('change'));
        }
        if (d.accion === 'cancelar') {
            document.getElementById('formCancelar').action = base + d.id + '/cancelar';
            document.getElementById('canNombre').textContent = d.nombre;
            document.getElementById('canMotivo').value = '';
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
        // Se muestran de a POR_PAGINA; el buscador y los filtros revisan todos los alquileres
        var POR_PAGINA = 20;
        var limite = POR_PAGINA;
        var mas = document.getElementById('hbMas');
        var masInfo = document.getElementById('hbMasInfo');
        var masBtn = document.getElementById('hbMasBtn');
        var sinResultados = document.getElementById('hbSinResultados');
        var items = document.querySelectorAll('.hb-item');

        function filtrar() {
            var texto = buscar.value.trim().toLowerCase();
            var coinciden = 0;
            items.forEach(function (el) {
                var okFase = fase === '' || el.dataset.fase === fase;
                var okTexto = el.dataset.texto.indexOf(texto) !== -1;
                var ok = okFase && okTexto;
                if (ok) { coinciden++; }
                el.style.display = (ok && coinciden <= limite) ? '' : 'none';
            });
            var visibles = Math.min(coinciden, limite);
            if (mas) {
                mas.hidden = coinciden <= limite;
                masInfo.textContent = 'Mostrando ' + visibles + ' de ' + coinciden;
                masBtn.lastChild.textContent = ' Ver ' + Math.min(POR_PAGINA, coinciden - visibles) + ' más';
            }
            if (sinResultados) { sinResultados.hidden = coinciden > 0 || items.length === 0; }
        }

        function desdeCero() { limite = POR_PAGINA; filtrar(); }

        if (masBtn) {
            masBtn.addEventListener('click', function () { limite += POR_PAGINA; filtrar(); });
        }
        buscar.addEventListener('input', desdeCero);
        filtrar();

        chips.addEventListener('click', function (ev) {
            var b = ev.target.closest('.chip');
            if (!b) { return; }
            chips.querySelectorAll('.chip').forEach(function (c) { c.classList.remove('active'); });
            b.classList.add('active');
            fase = b.dataset.f;
            desdeCero();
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

/* =========================================================
   Disponibilidad en los formularios de alquiler.
   Al marcar equipos muestra en qué fechas ya están ocupados y, si las fechas
   elegidas se cruzan, lo avisa y no deja enviar el formulario.
   (El servidor vuelve a revisarlo al guardar; esto es solo para avisar antes.)
   ========================================================= */
document.addEventListener('DOMContentLoaded', function () {
    var cajas = document.querySelectorAll('.hb-disp');
    if (!cajas.length) { return; }

    var ocupados = null;      // lista de la API, se pide una sola vez
    var pidiendo = null;

    function cargar(url) {
        if (ocupados) { return Promise.resolve(ocupados); }
        if (!pidiendo) {
            pidiendo = fetch(url, { credentials: 'same-origin' })
                .then(function (r) { if (!r.ok) { throw new Error('HTTP ' + r.status); } return r.json(); })
                .then(function (json) { ocupados = json; return json; })
                .catch(function (e) { pidiendo = null; throw e; });
        }
        return pidiendo;
    }

    function fecha(iso) {
        var p = iso.split('-');
        return new Date(+p[0], +p[1] - 1, +p[2])
            .toLocaleDateString('es-CO', { day: 'numeric', month: 'short', year: 'numeric' });
    }

    function hoyIso() {
        var d = new Date();
        return d.getFullYear() + '-' + String(d.getMonth() + 1).padStart(2, '0') + '-' + String(d.getDate()).padStart(2, '0');
    }

    function el(tag, clase, texto) {
        var n = document.createElement(tag);
        if (clase) { n.className = clase; }
        if (texto != null) { n.textContent = texto; }
        return n;
    }

    cajas.forEach(function (caja) {
        var form = caja.closest('form');
        var ini = form.querySelector('.js-inicio');
        var fin = form.querySelector('.js-fin');
        var chks = form.querySelectorAll('.eq-chk');

        function pintar() {
            var marcados = Array.prototype.filter.call(chks, function (c) { return c.checked; });
            caja.replaceChildren();
            fin.setCustomValidity('');
            if (!marcados.length) { return; }

            cargar(caja.dataset.api).then(function (lista) {
                caja.replaceChildren();
                fin.setCustomValidity('');
                var hoy = hoyIso();
                var propio = form.dataset.alquiler || '';
                var desde = ini.value, hasta = fin.value || ini.value;
                var choques = 0, filas = [];

                marcados.forEach(function (c) {
                    var nombre = c.closest('.eq-opt').querySelector('span').textContent;
                    var rangos = lista.filter(function (o) {
                        return String(o.equipoId) === c.value && o.fin >= hoy
                            && !(propio && String(o.id) === propio);
                    }).sort(function (a, b) { return a.inicio < b.inicio ? -1 : 1; });
                    if (!rangos.length) { return; }

                    var fila = el('div', 'hb-disp-eq');
                    fila.appendChild(el('b', null, nombre));
                    var ul = el('ul');
                    rangos.forEach(function (o) {
                        var cruza = desde && o.inicio <= hasta && o.fin >= desde;
                        if (cruza) { choques++; }
                        var li = el('li', cruza ? 'cruza' : null,
                            'Ocupado del ' + fecha(o.inicio) + ' al ' + fecha(o.fin));
                        if (cruza) { li.appendChild(el('span', 'hb-disp-tag', 'Se cruza con tus fechas')); }
                        ul.appendChild(li);
                    });
                    fila.appendChild(ul);
                    filas.push(fila);
                });

                if (!filas.length) {
                    caja.appendChild(el('p', 'hb-disp-ok', 'Los equipos marcados están libres.'));
                    return;
                }
                var tit = el('p', 'hb-disp-tit' + (choques ? ' error' : ''),
                    choques ? 'Algún equipo ya está alquilado en esas fechas. Elige otras fechas u otro equipo.'
                            : 'Fechas en que estos equipos ya están alquilados:');
                caja.appendChild(tit);
                filas.forEach(function (f) { caja.appendChild(f); });
                if (choques) { fin.setCustomValidity('Algún equipo ya está alquilado en esas fechas.'); }
            }).catch(function () {
                caja.replaceChildren(el('p', 'hb-disp-tit', 'No se pudo revisar la disponibilidad. Al guardar se revisa de nuevo.'));
            });
        }

        chks.forEach(function (c) { c.addEventListener('change', pintar); });
        ini.addEventListener('change', pintar);
        fin.addEventListener('change', pintar);
    });
});

// Cliente guardado: al escogerlo se llenan el nombre y la clínica del alquiler
document.addEventListener('change', function (ev) {
    var sel = ev.target.closest('.js-cliente');
    if (!sel || !sel.value) { return; }
    var op = sel.options[sel.selectedIndex];
    var form = sel.form;
    form.querySelector('.js-cli-nombre').value = op.dataset.nombre || '';
    if (op.dataset.clinica) { form.querySelector('.js-cli-clinica').value = op.dataset.clinica; }
});

// Documentos con opciones (empresa y precios)
document.addEventListener('DOMContentLoaded', function () {
    var modal = document.getElementById('modalDocs');
    if (!modal) { return; }
    var id = null;
    var emp = document.getElementById('docEmpresa');
    var pre = document.getElementById('docPrecios');
    function armar(base, descargar, conPrecios) {
        var q = [];
        if (emp.value) { q.push('empresa=' + encodeURIComponent(emp.value)); }
        if (conPrecios === false) { q.push('precios=false'); }
        if (descargar) { q.push('descargar=true'); }
        return base + id + (q.length ? '?' + q.join('&') : '');
    }
    function actualizar() {
        if (id === null) { return; }
        document.getElementById('docRemVer').href = armar(modal.dataset.rem, false, pre.checked);
        document.getElementById('docRemDes').href = armar(modal.dataset.rem, true, pre.checked);
        document.getElementById('docCobVer').href = armar(modal.dataset.fac, false);
        document.getElementById('docCobDes').href = armar(modal.dataset.fac, true);
    }
    document.addEventListener('click', function (ev) {
        var b = ev.target.closest('[data-docs]');
        if (b) { id = b.dataset.id; actualizar(); }
    });
    emp.addEventListener('change', actualizar);
    pre.addEventListener('change', actualizar);
});
