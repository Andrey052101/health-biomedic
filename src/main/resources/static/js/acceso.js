// Pantallas de ingreso, registro y recuperación de contraseña.
document.addEventListener('DOMContentLoaded', function () {
    // Pestañas "Ingresar" / "Solicitar cuenta"
    document.querySelectorAll('[data-ver]').forEach(function (b) {
        b.addEventListener('click', function () {
            var x = b.dataset.ver;
            document.getElementById('form-login').style.display = x === 'login' ? 'block' : 'none';
            document.getElementById('form-reg').style.display = x === 'reg' ? 'block' : 'none';
            document.getElementById('tab-login').classList.toggle('on', x === 'login');
            document.getElementById('tab-reg').classList.toggle('on', x === 'reg');
        });
    });
    // Botón del ojo: mostrar u ocultar la contraseña
    document.querySelectorAll('button.ojo').forEach(function (btn) {
        btn.addEventListener('click', function () {
            var input = btn.parentElement.querySelector('input');
            var mostrar = input.type === 'password';
            input.type = mostrar ? 'text' : 'password';
            btn.querySelector('i').className = mostrar ? 'bi bi-eye-slash' : 'bi bi-eye';
        });
    });
});

// Google llama a esta función (data-callback="hbGoogle") con el token de la cuenta
window.hbGoogle = function (resp) {
    var f = document.getElementById('formGoogle');
    f.credential.value = resp.credential;
    // Si está en "Solicitar cuenta", respeta lo que eligió (doctor o empresa)
    var reg = document.getElementById('form-reg');
    var tipo = reg.style.display !== 'none' && reg.querySelector('input[name=tipo]:checked');
    f.tipo.value = tipo ? tipo.value : 'CLIENTE';
    f.submit();
};
