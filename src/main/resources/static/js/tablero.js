// Tablero: una sola ayuda flotante para barras y medidores (mouse y teclado). Valor primero, etiqueta después.
document.addEventListener('DOMContentLoaded', function () {
    var tip = document.getElementById('tip');
    var v = document.getElementById('tipV');
    var l = document.getElementById('tipL');
    if (!tip) { return; }
    function mostrar(el, x, y) {
        v.textContent = el.dataset.tipV || '';
        l.textContent = el.dataset.tipL || '';
        tip.hidden = false;
        var r = tip.getBoundingClientRect();
        var left = Math.min(Math.max(8, x - r.width / 2), window.innerWidth - r.width - 8);
        tip.style.left = left + 'px';
        tip.style.top = Math.max(8, y - r.height - 12) + 'px';
    }
    function ocultar() { tip.hidden = true; }
    document.querySelectorAll('[data-tip-v]').forEach(function (el) {
        el.addEventListener('pointermove', function (ev) { mostrar(el, ev.clientX, ev.clientY); });
        el.addEventListener('pointerleave', ocultar);
        el.addEventListener('focus', function () {
            var r = el.getBoundingClientRect();
            mostrar(el, r.left + r.width / 2, r.top);
        });
        el.addEventListener('blur', ocultar);
    });
    window.addEventListener('scroll', ocultar, { passive: true });
});
