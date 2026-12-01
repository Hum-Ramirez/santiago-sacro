# Mapa de la integracion: que archivo atiende cada accion

Documento de apoyo de la entrega 3. Para cada accion de la aplicacion movil,
el recorrido completo: desde la pantalla hasta la tabla del servidor.

Sirve para dos cosas: documentar la integracion y guiar el video, donde hay
que mostrar la app a un lado y el codigo del backend al otro.

## Como leerlo

Cada accion tiene tres bloques:

- **En la app** — la cadena pantalla, ViewModel, repositorio, interfaz de Retrofit
- **Viaja** — el metodo HTTP, la ruta y el cuerpo
- **En el backend** — la cadena controlador, servicio, repositorio, entidad

Los numeros de linea son del codigo de esta entrega.

## El patron, una vez

Las dos capas estan organizadas igual, y esa simetria es lo que hace que la
integracion sea corta de explicar:

| En la app | En el backend | De que se encarga |
|---|---|---|
| `ui/pantallas/` | — | Dibujar |
| `ui/viewmodel/` | `controller/` | Recibir la accion y responder |
| `data/repository/` | `service/` | Las reglas de negocio |
| `data/local/Daos.kt` | `repository/Repositorios.kt` | Hablar con la base |
| `data/local/Entidades.kt` | `domain/` | Las tablas |

Los dos proyectos guardan todas sus interfaces de acceso a datos en **un solo
archivo**: `Daos.kt` en la app y `Repositorios.kt` en el backend.

Y una pieza que no tiene equivalente al otro lado:
`data/remote/ClienteRetrofit.kt`, cuyo interceptor agrega la cabecera
`Authorization: Bearer <token>` a **todas** las peticiones. Ningun repositorio
tiene que acordarse de hacerlo.

---

## 1. Registrar un usuario

La accion que pidio el profesor mostrar explicitamente.

**En la app**
`PantallaRegistro.kt` -> `AccesoViewModel.registrarse()` ->
`AuthRepositorio.registrar()` **linea 75** -> `ApiSantiagoSacro.registrar()` **linea 14**

**Viaja**
```
POST /api/auth/registro
{ "nombre": "...", "correo": "...", "clave": "..." }
```

**En el backend**
`AuthController.registro()` **linea 19** -> `AuthService.registrar()` **linea 28** ->
`UsuarioRepository` (en `repository/Repositorios.kt`) -> `domain/Usuario.kt`

**Que mostrar**
En la consola de IntelliJ aparece el `insert into usuario`. En
`http://localhost:8080/h2-console`, la fila nueva en la tabla `usuario`, con la
columna `clave_hash` ilegible: es BCrypt, no la clave en texto.

El rol no viaja en la peticion. Lo asigna `AuthService`, que siempre crea
VISITANTE: nadie puede registrarse y darse permisos de encargado.

---

## 2. Iniciar sesion

**En la app**
`PantallaAcceso.kt` -> `AccesoViewModel.ingresar()` ->
`AuthRepositorio.login()` **linea 48** -> `ApiSantiagoSacro.login()` **linea 17**

**Viaja**
```
POST /api/auth/login
{ "correo": "...", "clave": "..." }
```

**En el backend**
`AuthController.login()` **linea 23** -> `AuthService.login()` **linea 49** ->
`UsuarioRepository` -> `security/JwtService.kt`, que firma el token con HS384

**Que mostrar**
La respuesta trae el campo `token`: un JWT de tres partes separadas por puntos.
Vale la pena decir que no esta encriptado sino **firmado**: cualquiera puede
leer su contenido, pero nadie puede falsificarlo sin la clave secreta, que esta
en `application.yml` bajo `santiagosacro.jwt.secreto`.

El algoritmo no se elige en el codigo: `JwtService` llama a `signWith(clave)` sin
nombrarlo, y jjwt toma el mas fuerte que soporte el largo de la clave. Con 424
bits resulta HS384. El texto del secreto dice "hs256", pero es solo una cadena
de caracteres y no decide nada.

Desde ese momento el interceptor de `ClienteRetrofit.kt` adjunta el token en
cada peticion, y `security/JwtAuthFilter.kt` lo valida al llegar.

---

## 3. Ver el mapa con los seis recintos

**En la app**
`PantallaMapa.kt` -> `MapaViewModel.cargar()` ->
`RecintoRepositorio.listar()` **linea 42** -> `ApiSantiagoSacro.listarRecintos()` **linea 24**

**Viaja**
```
GET /api/recintos
```

**En el backend**
`RecintoController.listar()` **linea 24** -> `RecintoService.listar()` ->
`RecintoRepository` -> `domain/Recinto.kt`

**Que mostrar**
El `select` sobre `recinto` en la consola. Y en la app, que al apagar el
backend el mapa **sigue mostrando los seis recintos**: eso es el cache de Room
trabajando, en `RecintoRepositorio.cachearResumenes()`.

---

## 4. Abrir la ficha de un recinto

**En la app**
`PantallaFicha.kt` -> `FichaViewModel.cargar()` ->
`RecintoRepositorio.detalle()` **linea 87** -> `ApiSantiagoSacro.detalleRecinto()` **linea 38**

**Viaja**
```
GET /api/recintos/{id}
```

**En el backend**
`RecintoController.detalle()` **linea 42** -> `RecintoService.detalle()` **linea 45** ->
`RecintoRepository` + `BloqueRepository` + `EventoRepository` -> `domain/Recinto.kt`

**Que mostrar**
Un solo endpoint devuelve el recinto, sus horarios, sus bloques
excepcionales, su galeria y sus eventos proximos. En la consola se ven varios
`select`, porque el servicio arma la respuesta desde tres repositorios.

Aqui estan los campos de patrimonio que se agregaron en esta entrega:
`santoPatrono`, `anioConstruccion` y `fiestaPrincipal`. Existian solo en la
copia local de la app y hubo que agregarlos al servidor, en `domain/Recinto.kt`
y en `dto/RecintoDtos.kt`.

---

## 5. La cartelera y los chips de categoria

**En la app**
`PantallaCartelera.kt` -> `CarteleraViewModel.cargar()` ->
`EventoRepositorio.cartelera()` **linea 36** y `categorias()` **linea 58**

**Viaja**
```
GET /api/eventos
GET /api/catalogos/categorias
```

**En el backend**
`EventoController.cartelera()` **linea 22** -> `EventoService.cartelera()` **linea 25** ->
`EventoRepository` -> `domain/Evento.kt`

`CatalogoController.categorias()` **linea 21** -> `CategoriaEventoRepository` ->
`domain/CategoriaEvento.kt`

**Que mostrar**
Las categorias son dos cosas distintas en cada lado, y es un buen ejemplo de
los dos modelos: en el backend son una **tabla propia** (`categoria_evento`); en
la copia local no existen como tabla y se derivan de los eventos con un
`SELECT DISTINCT`, en `Daos.kt`.

Por eso `EventoRepositorio` guarda un mapa nombre-a-id en memoria: el evento
que entrega la API trae el nombre de la categoria, no su id, y la tabla local
necesita el id para que los chips puedan filtrar.

---

## 6. Solicitar un guia voluntario

**En la app**
`PantallaSolicitud.kt` -> `SolicitudViewModel.enviar()` ->
`SolicitudRepositorio.solicitar()` **linea 43** -> `ApiSantiagoSacro.solicitarGuia()` **linea 91**

**Viaja**
```
POST /api/recintos/{id}/solicitudes-guia
{ "fechaVisita": "...", "horaVisita": "...", "tamanoGrupo": 4, "contacto": "..." }
```

**En el backend**
`RecintoController.solicitarGuia()` **linea 76** -> `SolicitudService.crear()` **linea 29** ->
`SolicitudGuiaRepository` -> `domain/SolicitudGuia.kt`

**Que mostrar**
El `insert into solicitud_guia`. Y que el correo del solicitante **no viaja en
la peticion**: el backend lo saca del JWT. Si viajara, cualquiera podria crear
solicitudes a nombre de otro.

Esta escritura no tiene respaldo local, a diferencia de las lecturas. El
motivo esta comentado en el repositorio: una solicitud guardada solo en el
telefono no le llega a nadie, porque el encargado la consulta desde otra
sesion y otro dispositivo.

---

## 7. El encargado acepta o rechaza una solicitud

La accion mas interesante para mostrar, porque ahi se ve la autorizacion.

**En la app**
`PantallaPanel.kt` -> `PanelViewModel.gestionarSolicitud()` ->
`EncargadoRepositorio.gestionar()` **linea 174** -> `ApiSantiagoSacro.gestionarSolicitud()` **linea 84**

**Viaja**
```
PATCH /api/solicitudes/{id}
{ "aceptar": true, "idGuia": 1 }
```

**En el backend**
`EncargadoController.gestionar()` **linea 39** -> `SolicitudService.gestionar()` **linea 73** ->
`SolicitudGuiaRepository` + `EstadoSolicitudRepository` -> `domain/SolicitudGuia.kt`

**Que mostrar**
El `update solicitud_guia` en la consola.

Y la demostracion que vale la pena preparar: iniciar sesion como **encargado de
San Francisco** e intentar responder una solicitud de **La Merced**. El servidor
responde 403 y la app muestra "No tiene permiso para esta accion".

Eso no es un error: es `verificarQueAdministra` del backend funcionando. En la
entrega 2 esa misma regla estaba dentro del telefono, en el repositorio; al
integrar se movio al servidor, que es donde si se puede hacer cumplir. Un
telefono lo puede modificar su dueno; el servidor no.

---

## 8. El encargado cambia el estado de su recinto

**En la app**
`PantallaPanel.kt` -> `PanelViewModel.cambiarEstado()` ->
`EncargadoRepositorio.cambiarEstado()` **linea 78** -> `ApiSantiagoSacro.cambiarEstado()` **linea 60**

**Viaja**
```
PATCH /api/recintos/{id}/estado
{ "estado": "ABIERTO" }
```

**En el backend**
`RecintoController.cambiarEstado()` **linea 47** -> `RecintoService.cambiarEstado()` ->
`RecintoRepository` -> `domain/Recinto.kt`

**Que mostrar**
Se usa **PATCH** y no PUT porque se modifica un solo campo del recurso, no el
recurso completo. Es la misma distincion que en Room entre un `@Query` con
`UPDATE` por columna y un `@Update` con la entidad entera.

Cuando el servidor confirma, la app refresca esa columna en el cache con
`RecintoDao.cambiarEstado()`, para que el mapa muestre el estado nuevo incluso
si despues se cae la conexion.

---

## 9. El encargado publica un evento

**En la app**
`PantallaPanel.kt` -> `PanelViewModel.publicarEvento()` ->
`EncargadoRepositorio.publicarEvento()` **linea 104** -> `ApiSantiagoSacro.publicarEvento()` **linea 66**

**Viaja**
```
POST /api/recintos/{id}/eventos
{ "titulo": "...", "descripcion": "...", "idCategoria": 2, "fechaInicio": "...", "horaInicio": "..." }
```

**En el backend**
`RecintoController.publicarEvento()` **linea 66** -> `EventoService.crear()` **linea 52** ->
`EventoRepository` -> `domain/Evento.kt`

**Que mostrar**
El id del evento lo asigna el servidor. En la entrega 2 habia que calcularlo en
el telefono con `COALESCE(MAX(id), 0) + 1`, porque la tabla local conserva los
ids del servidor y su llave primaria no es `autoGenerate`. Ese calculo
desaparecio, y asi debe ser: quien genera un identificador es quien es dueno
del dato.

---

## 10. Leer un codigo QR

Es la unica accion que **no** habla con el backend al escanear.

**En la app**
`PantallaQr.kt` -> `QrViewModel.procesarQr()` -> `RecintoRepositorio.detalle()`

**Que mostrar**
El QR contiene `SANTIAGOSACRO-RECINTO-2`: un identificador, no datos. El
escaneo lo resuelve ML Kit dentro de Google Play Services, sin permiso de
camara, y lo unico que devuelve es ese texto. De ahi en adelante el flujo es el
mismo del punto 4: se extrae el numero y se pide la ficha al servidor.

Asi, si cambia un horario o se corrige una resena, se arregla en la base de
datos y **no hay que reimprimir las placas** de los templos.

---

## Lo que no se cachea, y por que

| Dato | Se cachea | Motivo |
|---|---|---|
| Recintos y fichas | Si | Cambian poco y son el contenido principal |
| Cartelera y categorias | Si | Mismo motivo |
| Solicitudes del visitante | Si | Mostrar el ultimo estado conocido es mejor que una pantalla vacia |
| Avisos vigentes | No | Cambian en el momento; un aviso vencido es peor que ninguno |
| Bandeja del encargado | No | Dato operativo: una solicitud ya respondida, mostrada como pendiente, se responderia dos veces |
| Galeria y bloques excepcionales | No | No tienen tabla local |
| Inicio de sesion | No | Un token lo tiene que emitir y firmar el servidor |
| Cualquier escritura | No | Una escritura que nadie autorizo no se puede guardar en ninguna parte |

La regla, en una frase: **leer funciona sin conexion; iniciar sesion y
escribir necesitan servidor.**

## Favoritos y ruta: lo que nunca sale del telefono

`RutaRepositorio` es el unico que no cambio en esta entrega, y es a proposito.
Los favoritos y las paradas de la ruta son del **dispositivo**, no de la red
patrimonial: no tienen tabla en el backend y no la necesitan. Son los dos
unicos casos donde los DAO devuelven `Flow`, porque la pantalla tiene que
reaccionar a un cambio hecho dentro de la propia app.
