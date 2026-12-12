// Calendario de equipos (las direcciones llegan en data-api, data-rem y data-fac).
(function () {
    var urls = document.currentScript.dataset;
    var URL_API = urls.api;
    var URL_REM = urls.rem;
    var URL_FAC = urls.fac;

    var PALETA = ['#009D71', '#2563eb', '#d97706', '#7c3aed', '#e11d48', '#0891b2', '#be185d', '#475569'];

    var datos = [];
    var calendario = null;
    var filtro = document.getElementById('hbFiltro');
    var detalle = document.getElementById('hbDetalle');
    var leyenda = document.getElementById('hbLeyenda');

    // Cada equipo conserva siempre el mismo color
    function colorDe(nombre) {
        var h = 0;
        for (var i = 0; i < nombre.length; i++) {
            h = (h * 31 + nombre.charCodeAt(i)) >>> 0;
        }
        return PALETA[h % PALETA.length];
    }

    function pad(n) { return (n < 10 ? '0' : '') + n; }
    function iso(d) { return d.getFullYear() + '-' + pad(d.getMonth() + 1) + '-' + pad(d.getDate()); }
    // FullCalendar trata la fecha final como exclusiva, así que se suma un día
    function masUnDia(texto) {
        var d = new Date(texto + 'T12:00:00');
        d.setDate(d.getDate() + 1);
        return iso(d);
    }
    function bonito(texto) {
        var p = texto.split('-');
        return p[2] + '/' + p[1] + '/' + p[0];
    }
    function dias(ini, fin) {
        return Math.round((new Date(fin + 'T12:00:00') - new Date(ini + 'T12:00:00')) / 86400000) + 1;
    }

    function construirEventos() {
        var nombre = filtro.value;
        var lista = [];
        datos.forEach(function (a, i) {
            if (nombre && a.equipo !== nombre) { return; }
            var c = colorDe(a.equipo);
            // Franja con el nombre del equipo
            lista.push({
                id: 'b' + i, title: a.equipo, start: a.inicio, end: masUnDia(a.fin), allDay: true,
                backgroundColor: c, borderColor: c, extendedProps: { idx: i }
            });
            // Sombreado de los días ocupados
            lista.push({
                id: 'f' + i, start: a.inicio, end: masUnDia(a.fin), allDay: true,
                display: 'background', backgroundColor: c
            });
        });
        return lista;
    }

    function fila(etiqueta, valor) {
        var p = document.createElement('div');
        p.className = 'hb-fila';
        var b = document.createElement('b');
        b.textContent = etiqueta + ': ';
        p.appendChild(b);
        p.appendChild(document.createTextNode(valor));
        return p;
    }

    function boton(texto, url, clase, nueva) {
        var a = document.createElement('a');
        a.className = 'btn btn-sm ' + clase;
        a.textContent = texto;
        a.href = url;
        if (nueva) { a.target = '_blank'; a.rel = 'noopener'; }
        return a;
    }

    // Todo el texto se inserta con textContent para que ningún dato pueda inyectar HTML
    function mostrar(a) {
        detalle.textContent = '';
        var t = document.createElement('h6');
        t.className = 'fw-bold mb-2';
        t.style.color = '#003817';
        t.textContent = a.equipo;
        detalle.appendChild(t);

        detalle.appendChild(fila('Período alquilado',
            bonito(a.inicio) + ' al ' + bonito(a.fin) + ' (' + dias(a.inicio, a.fin) + ' días)'));
        if (a.categoria) { detalle.appendChild(fila('Categoría', a.categoria)); }
        if (a.serie) { detalle.appendChild(fila('Serie', a.serie)); }
        if (a.invima) { detalle.appendChild(fila('INVIMA', a.invima)); }
        if (a.descripcion) { detalle.appendChild(fila('Descripción', a.descripcion)); }

        if (a.id !== undefined) {
            detalle.appendChild(fila('Cliente', a.cliente));
            detalle.appendChild(fila('Clínica / Hospital', a.clinica));
            var acc = document.createElement('div');
            acc.className = 'hb-acciones';
            acc.appendChild(boton('Ver remisión', URL_REM + a.id, 'btn-outline-info', true));
            acc.appendChild(boton('Descargar remisión', URL_REM + a.id + '?descargar=true', 'btn-outline-secondary', false));
            acc.appendChild(boton('Ver cuenta de cobro', URL_FAC + a.id, 'btn-outline-success', true));
            acc.appendChild(boton('Descargar cuenta de cobro', URL_FAC + a.id + '?descargar=true', 'btn-outline-secondary', false));
            detalle.appendChild(acc);
        } else {
            var n = document.createElement('div');
            n.className = 'hb-privado';
            n.textContent = 'Equipo no disponible en estas fechas. Los datos del cliente son privados.';
            detalle.appendChild(n);
        }
        detalle.style.display = 'block';
        if (detalle.scrollIntoView) { detalle.scrollIntoView({ behavior: 'smooth', block: 'nearest' }); }
    }

    function llenarFiltro() {
        var vistos = {};
        datos.forEach(function (a) {
            if (!vistos[a.equipo]) {
                vistos[a.equipo] = true;
                var o = document.createElement('option');
                o.value = a.equipo;
                o.textContent = a.equipo;
                filtro.appendChild(o);
            }
        });
    }

    // Leyenda de colores: al hacer clic en un equipo se filtra el calendario
    function llenarLeyenda() {
        var vistos = {};
        datos.forEach(function (a) {
            if (vistos[a.equipo]) { return; }
            vistos[a.equipo] = true;
            var b = document.createElement('button');
            b.type = 'button';
            b.className = 'hb-ley';
            b.dataset.nombre = a.equipo;
            var punto = document.createElement('span');
            punto.className = 'dot';
            punto.style.background = colorDe(a.equipo);
            b.appendChild(punto);
            b.appendChild(document.createTextNode(a.equipo));
            b.addEventListener('click', function () {
                filtro.value = (filtro.value === a.equipo) ? '' : a.equipo;
                filtro.dispatchEvent(new Event('change'));
            });
            leyenda.appendChild(b);
        });
        if (!leyenda.children.length) { leyenda.style.display = 'none'; }
    }

    function marcarLeyenda() {
        leyenda.querySelectorAll('.hb-ley').forEach(function (b) {
            b.classList.toggle('on', b.dataset.nombre === filtro.value);
        });
    }

    function iniciar() {
        calendario = new FullCalendar.Calendar(document.getElementById('hbCalendario'), {
            initialView: 'dayGridMonth',
            locale: 'es',
            firstDay: 1,
            height: 'auto',
            dayMaxEvents: 3,
            eventDisplay: 'block',
            headerToolbar: { left: 'prev,next today', center: 'title', right: 'dayGridMonth,listMonth' },
            buttonText: { today: 'Hoy', month: 'Mes', list: 'Lista' },
            noEventsText: 'No hay equipos alquilados en este período',
            moreLinkText: 'más',
            events: function (info, ok) { ok(construirEventos()); },
            eventClick: function (info) {
                info.jsEvent.preventDefault();
                var i = info.event.extendedProps.idx;
                if (i !== undefined) { mostrar(datos[i]); }
            }
        });
        calendario.render();
        filtro.addEventListener('change', function () {
            detalle.style.display = 'none';
            marcarLeyenda();
            calendario.refetchEvents();
        });
    }

    fetch(URL_API, { credentials: 'same-origin' })
        .then(function (r) {
            if (!r.ok) { throw new Error('HTTP ' + r.status); }
            return r.json();
        })
        .then(function (json) {
            datos = json;
            llenarFiltro();
            llenarLeyenda();
            iniciar();
        })
        .catch(function () {
            document.getElementById('hbCalendario').innerHTML =
                '<div class="alert alert-warning mb-0">No se pudo cargar el calendario. Recarga la página.</div>';
        });
})();
