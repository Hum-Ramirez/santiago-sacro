# Santiago Sacro

*Templos, arte e historia de Santiago*

MVP movil para la Red Patrimonial del Arzobispado de Santiago.
Asignatura **DSY1105 Desarrollo de Aplicaciones Moviles**, Duoc UC.

Entrega correspondiente a la **Prueba 3**: proyecto completo, con la
aplicacion movil consumiendo la API REST del backend.

## Contenido del repositorio

```
santiago-sacro/
├── backend/              API REST en Kotlin + Spring Boot (JWT, JPA, H2)
├── android/              App movil en Kotlin + Jetpack Compose (MVVM, Room)
├── MAPA_APP_BACKEND.md   Que archivo del backend atiende cada accion de la app
└── README.md
```

Cada carpeta tiene su propio README con instrucciones detalladas.

## Las dos partes ahora estan conectadas

A diferencia de la entrega anterior, donde el enunciado pedia expresamente que
la aplicacion **no** se conectara al backend, en esta entrega la app consume la
API REST.

La estrategia es **la red primero, la copia local despues**:

1. El repositorio pide los datos al backend.
2. Si responde, guarda una copia en Room y devuelve lo que llego.
3. Si no responde, lee la copia guardada y devuelve eso.

El servidor es la fuente de verdad; la base local de 7 tablas paso de ser la
fuente de datos a ser un **cache**. Eso cierra la HU14 en su parte de lectura:
la aplicacion sigue funcionando con el backend apagado, mostrando lo ultimo que
alcanzo a sincronizar.

La regla, en una frase: **leer funciona sin conexion; iniciar sesion y
escribir necesitan servidor.** Una escritura que nadie autorizo no se puede
guardar en ninguna parte, y un token de sesion lo tiene que firmar el servidor.

El cambio no toco ninguna pantalla ni ningun ViewModel: los repositorios
conservaron sus firmas y solo cambio de donde construyen los DTO.

## Como ejecutar el proyecto completo

**1. El backend primero.** Abrir `backend` en IntelliJ y ejecutar
`SantiagoSacroApplication.kt`. Queda en `http://localhost:8080` con los datos
sinteticos ya cargados.

Los datos ahora **persisten entre reinicios**: la base H2 vive en el archivo
`backend/datos/santiagosacro.mv.db`. Para reiniciar los datos desde cero, basta
borrar esa carpeta.

La consola de la base queda en `http://localhost:8080/h2-console`, con la URL
JDBC `jdbc:h2:file:./datos/santiagosacro`, usuario `sa` y clave vacia.

**2. Despues la app.** Abrir `android` en Android Studio y ejecutar en un
emulador **con Google Play Services** (el lector de QR lo necesita).

La aplicacion apunta a `http://10.0.2.2:8080/`, que es la direccion con la que
el emulador alcanza el localhost del computador.

> **Para instalar el APK en un telefono fisico** hay que compilar con la IP
> local del computador en vez de `10.0.2.2`, que es un alias que solo traduce
> el emulador. Las instrucciones estan en `android/README.md`.

### Cuentas de prueba

| Correo | Clave | Rol |
|---|---|---|
| `visitante@correo.cl` | `Visita123` | Visitante |
| `encargado.sanfrancisco@iglesiadesantiago.cl` | `Encargado123` | Encargado de San Francisco |
| `encargado.lamerced@iglesiadesantiago.cl` | `Encargado123` | Encargado de La Merced |
| `admin@santiagosacro.cl` | `Admin123` | Administrador |

Las claves se guardan en el backend con BCrypt. La app no guarda ninguna clave.

## Cobertura de la Prueba 3

| Exigencia del enunciado | Estado |
|---|---|
| Proyecto completo: app movil + backend | 47 archivos Kotlin en la app, 42 en el backend |
| Aplicacion consumiendo la API REST | 18 endpoints consumidos de los 24 disponibles |
| Autenticacion | JWT firmado con HS256, claves con BCrypt, autorizacion por recinto |
| Base de datos del servidor | H2 en archivo, 14 tablas, con persistencia entre reinicios |
| Base de datos local | Room con 7 tablas, como cache de la API |
| Lectura de codigos QR | ML Kit Google Code Scanner, sin permiso de camara |
| Recurso nativo | GPS con FusedLocationProvider y formula de Haversine |
| APK firmado | `assembleRelease` con keystore propio, fuera del repositorio |
| Video de presentacion | Entregado aparte |

El documento `MAPA_APP_BACKEND.md` recorre las diez acciones principales de la
aplicacion y, para cada una, nombra el archivo y la linea del backend que la
atiende. Es la documentacion de la integracion y la guia del video.

## Alcance frente a las historias de usuario

De las 31 historias comprometidas:

- **23 implementadas**
- **4 parciales**: HU10 (ubicar un evento en el mapa), HU13 (el visitante ve los
  bloques excepcionales, pero el encargado no los crea desde la app), HU14
  (sincroniza lecturas, sin cola de escrituras pendientes) y HU25 (los guias
  vienen del servidor, pero no se administran desde la app)
- **4 pendientes**: HU05 (galeria), HU19 (rutas sugeridas), HU29 (publicar
  avisos) y HU30 (editar o cancelar un evento), todas de prioridad *Should*

**De las 18 historias Must, 16 estan completas y 2 parciales.** Ninguna queda
sin implementar.

El detalle historia por historia esta en el documento de historias de usuario
de la entrega.

## Datos ficticios

Conforme al punto 4 del anexo de requerimiento, el sistema funciona
exclusivamente con datos sinteticos creados para el ejercicio academico. No se
utiliza informacion real de las entidades del Arzobispado de Santiago.
