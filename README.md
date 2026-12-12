# Health Biomedic

Aplicación web para gestionar el alquiler de equipos médicos de **HEALTHBIOMEDIC S.A.S.**:
inventario, alquileres, calendario de disponibilidad, remisiones y cuentas de cobro en PDF,
reportes en Excel, usuarios con aprobación y recuperación de contraseña por correo.

## Tecnologías
- **Backend:** Java 21, Spring Boot 4 (Spring MVC, Data JPA, Mail, Validation), BCrypt
- **Frontend:** Thymeleaf, Bootstrap 5, FullCalendar
- **Base de datos:** MySQL (pruebas con H2 en memoria)
- **Documentos:** OpenPDF (PDF) y Apache POI (Excel)
- **Publicación:** túnel de Cloudflare hacia el puerto 8081

## Configuración local
Los datos privados van en `src/main/resources/application-local.properties`, que **no se sube** a GitHub.
Debe tener estas claves (con tus valores):

```properties
spring.datasource.url=jdbc:mysql://127.0.0.1:3306/healthbiomedic
spring.datasource.username=
spring.datasource.password=
app.admin.username=
app.admin.password=
app.admin.nombre=
app.backup.mysqldump=C:/Program Files/MySQL/MySQL Server 8.0/bin/mysqldump.exe

# Correo (recuperar contraseña, avisos y recordatorios) con una "clave de aplicación" de Google
spring.mail.host=smtp.gmail.com
spring.mail.port=587
spring.mail.username=
spring.mail.password=
spring.mail.properties.mail.smtp.auth=true
spring.mail.properties.mail.smtp.starttls.enable=true
```

Si el correo no está configurado o la clave es incorrecta, el super admin ve un aviso en **Usuarios**.

## Ejecutar
```bash
./mvnw spring-boot:run        # http://localhost:8081
./mvnw test                   # pruebas automáticas (no necesitan MySQL)
./mvnw package                # genera target/remisiones-0.0.1-SNAPSHOT.jar
```

## Seguridad
- Contraseñas cifradas con BCrypt; protección anti-CSRF en todos los formularios; cabeceras de seguridad (CSP, HSTS).
- Bloqueo por intentos fallidos al estilo Facebook: por cuenta y por equipo, con esperas de 1, 5, 15 y 60 minutos,
  y aviso por correo al dueño de la cuenta.
- La IP real se toma de `CF-Connecting-IP` (Cloudflare) y solo si la petición llega por el túnel local.
- Cada alquiler pertenece a una cuenta (por id): nadie ve alquileres ajenos.
- Las páginas de error solo muestran el número del error.
- Copia de seguridad diaria de la base de datos (2:00 a. m.), comprimida, se guardan 30 días.
