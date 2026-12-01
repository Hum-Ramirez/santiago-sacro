# Santiago Sacro — App Android

Aplicacion movil del MVP **Santiago Sacro**, asignatura DSY1105, Duoc UC.
Entrega correspondiente a la Prueba 3.

## 1. Tecnologias

| Capa | Tecnologia |
|---|---|
| Lenguaje | Kotlin 2.0 |
| UI | Jetpack Compose + Material Design 3 |
| Arquitectura | MVVM + Navigation Compose |
| Red | Retrofit + OkHttp, con interceptor del token JWT |
| Cache local | Room (SQLite) — 7 tablas |
| Lectura de QR | ML Kit Google Code Scanner |
| Recurso nativo | GPS (FusedLocationProvider) |
| minSdk / targetSdk | 24 / 35 |

## 2. La estrategia de datos

La aplicacion consume la API REST del backend. Room dejo de ser la fuente de
datos y paso a ser un **cache**:

```
Pantalla -> ViewModel -> Repositorio -> API REST (fuente de verdad)
                              |              |
                              |              v
                              |           Room (copia local)
                              v
                     si la red falla, lee de Room
```

Donde si y donde no hay respaldo local:

| Operacion | Respaldo sin conexion | Por que |
|---|---|---|
| Recintos, fichas, cartelera | Si | Contenido que cambia poco |
| Solicitudes del visitante | Si | El ultimo estado conocido sirve |
| Avisos vigentes | No | Un aviso vencido es peor que ninguno |
| Bandeja del encargado | No | Dato operativo, se necesita fresco |
| Iniciar sesion | No | El token lo tiene que firmar el servidor |
| Cualquier escritura | No | Sin autorizacion no se puede guardar |

Los dos archivos que sostienen la traduccion entre los dos modelos:

- `data/repository/MapeadoresLocales.kt` — filas de Room hacia los DTO
- `data/repository/MapeadoresRemotos.kt` — DTO de la API hacia filas de Room

## 3. Como ejecutar

1. **Levantar el backend primero** (ver `../README.md`). Sin el, la aplicacion
   arranca igual, pero con los datos sembrados localmente.
2. Abrir la carpeta `android` en Android Studio y esperar la sincronizacion de
   Gradle.
3. Ejecutar en un emulador **con Google Play Services** (el lector de QR lo
   necesita).

La direccion del backend esta en `app/build.gradle.kts`, en el campo `URL_API`
de `defaultConfig`. Por omision es `http://10.0.2.2:8080/`.

### Probar en un telefono fisico

`10.0.2.2` es un alias que **solo el emulador** traduce al localhost del
computador. En un telefono real no apunta a ninguna parte. Para probar en un
dispositivo:

1. Averiguar la IP local del computador con `ipconfig` (por ejemplo
   `192.168.1.10`).
2. En `app/build.gradle.kts`, comentar la linea de `URL_API` con `10.0.2.2` y
   descomentar la siguiente, con esa IP.
3. En `app/src/main/res/xml/network_security_config.xml`, descomentar el
   `<domain>` y poner la misma IP.
4. El telefono y el computador tienen que estar en la misma red, y el firewall
   de Windows debe permitir el puerto 8080.

Si la IP del computador cambia, hay que repetir los pasos 2 y 3 y volver a
compilar.

### Seguridad de red

El trafico HTTP sin cifrar esta permitido **solo** hacia las direcciones
declaradas en `res/xml/network_security_config.xml`, referenciado desde el
manifest con `android:networkSecurityConfig`. Se hace asi, dominio por dominio,
en vez de usar `android:usesCleartextTraffic="true"`, que abriria el HTTP hacia
cualquier servidor de internet.

### Pruebas unitarias

```bash
./gradlew testDebugUnitTest
```

## 4. APK firmado

### Generar el keystore

Una sola vez, desde la carpeta `android`:

```bash
keytool -genkeypair -v -keystore santiago-sacro.jks \
    -alias santiago-sacro -keyalg RSA -keysize 2048 -validity 10000
```

En Windows, si `keytool` no se encuentra en el PATH, usar el que trae Android
Studio:

```
"C:\Program Files\Android\Android Studio\jbr\bin\keytool.exe"
```

Pide una clave para el keystore, otra para la llave, y algunos datos de
identificacion. **Anotar las dos claves**: sin ellas el keystore no sirve.

### Configurar las credenciales

Copiar `keystore.properties.ejemplo` como `keystore.properties`, en la misma
carpeta `android`, y rellenarlo:

```properties
storeFile=santiago-sacro.jks
storePassword=la_clave_del_keystore
keyAlias=santiago-sacro
keyPassword=la_clave_de_la_llave
```

Ni `keystore.properties` ni los archivos `.jks` van al repositorio: ya estan en
`.gitignore`. Dos razones:

1. Cualquiera con el keystore puede firmar una aplicacion haciendose pasar por
   esta.
2. Si se pierde, **nunca mas** se puede publicar una actualizacion de la misma
   aplicacion: Android exige que todas las versiones lleven la misma firma.

El bloque de firma en `build.gradle.kts` esta protegido con `exists()`, asi que
el proyecto compila igual en un computador que no tenga el keystore; en ese
caso el APK sale sin firmar.

### Generar el APK

```bash
./gradlew assembleRelease
```

El resultado es **un solo archivo**: `app/build/outputs/apk/release/app-release.apk`.
Pesa entre 10 y 25 MB, y adentro va todo: codigo compilado, recursos, iconos y
librerias. Un APK es tecnicamente un ZIP; renombrandolo se puede ver el
`classes.dex`, la carpeta `res/` y el bloque de firma.

Para verificar que quedo firmado:

```bash
"C:\Users\<usuario>\AppData\Local\Android\Sdk\build-tools\35.0.0\apksigner.bat" verify -v app-release.apk
```

Version de esta entrega: `versionCode = 3`, `versionName = "3.0"`.

## 5. Pantallas

Son **10 pantallas y 9 ViewModels**: `PantallaAcceso` y `PantallaRegistro`
comparten `AccesoViewModel`, porque trabajan sobre el mismo estado de sesion.
Y una sola Activity: navegar es cambiar que Composable se dibuja, no lanzar
una pantalla nueva del sistema.

| Pantalla | Archivo | Que resuelve |
|---|---|---|
| Mapa | `PantallaMapa.kt` | HU03, HU07, HU08, HU28: mapa, busqueda, GPS y avisos |
| Ficha patrimonial | `PantallaFicha.kt` | HU04, HU06, HU13, HU26 |
| Cartelera | `PantallaCartelera.kt` | HU09, HU27 |
| Mi ruta | `PantallaRuta.kt` | HU16, HU17, HU18, HU20 |
| Favoritos | `PantallaFavoritos.kt` | HU26, resuelto solo con Room |
| Lector QR | `PantallaQr.kt` | HU31 |
| Solicitar guia | `PantallaSolicitud.kt` | HU21, HU22 |
| Acceso | `PantallaAcceso.kt` | HU01, HU02 |
| Registro | `PantallaRegistro.kt` | Registro de visitante, siempre rol VISITANTE |
| Panel del encargado | `PantallaPanel.kt` | HU11, HU12, HU23, HU24, HU25 |

## 6. Cache local

Las 7 entidades estan en `data/local/Entidades.kt`, sus consultas en `Daos.kt`,
y ambas se registran en `BaseDatos.kt`.

| Tabla | Para que |
|---|---|
| `recinto_local` | Cache de los recintos de la red |
| `horario_local` | Horario de atencion, relacion 1:N con recinto |
| `evento_local` | Cache de la cartelera |
| `usuario_local` | Cache del perfil: nombre, rol y recinto administrado |
| `solicitud_local` | Cache de las solicitudes del visitante |
| `favorito` | Marcas del visitante, solo del dispositivo |
| `parada_ruta` | Paradas del recorrido, solo del dispositivo |

`CategoriaLocal`, en el mismo archivo, **no es una tabla**: es la proyeccion de
un `SELECT DISTINCT` sobre `evento_local` que alimenta los chips de categoria
cuando no hay conexion.

La base esta en **version 5**. El esquema no cambio respecto de la entrega
anterior, pero la version subio a proposito para que
`fallbackToDestructiveMigration()` recree la base una vez y no queden mezcladas
las filas sembradas localmente con las que llegan del servidor, que traen sus
propios identificadores.

`Sembrador.kt` sigue existiendo y siembra datos sinteticos solo si las tablas
estan vacias. Es lo que permite que la aplicacion muestre algo en su primer
arranque sin servidor; en cuanto hay conexion, la sincronizacion sobrescribe
esos datos con los reales.

## 7. Decisiones defendibles

- **La autorizacion se fue al servidor.** En la entrega anterior
  `EncargadoRepositorio` comparaba el recinto administrado contra el recinto
  que se queria modificar, dentro del telefono. Ahora esa verificacion la hace
  `verificarQueAdministra` del backend, a partir del JWT. El telefono ya no
  decide quien tiene permiso: solo muestra la respuesta.
- **El resumen no se guarda con REPLACE.** `GET /api/recintos` devuelve menos
  campos que los que tiene la tabla local: sin direccion, sin resena y sin los
  datos de patrimonio, que solo vienen en el detalle. Guardarlo con REPLACE
  borraria esos campos cada vez que el visitante volviera al mapa. Por eso el
  cache usa `insertarSiFaltan` mas `actualizarResumen`, que juntos forman un
  upsert por columnas.
- **Los horarios se borran antes de insertarse.** Su id es `autoGenerate` y el
  que entrega la API no trae id: con REPLACE no habria nada que reemplazar y
  cada sincronizacion agregaria otro juego de filas.
- **Las categorias se resuelven con un catalogo en memoria.** El evento que
  entrega la API trae el nombre de la categoria, no su id, y la tabla local
  necesita el id para que los chips filtren.
- **Lectura de QR sin permiso de camara:** el Google Code Scanner muestra su
  propia pantalla dentro de Google Play Services y devuelve solo el texto. La
  aplicacion nunca abre la camara, asi que no declara `CAMERA`.
- **El QR lleva un identificador, no datos:** contiene
  `SANTIAGOSACRO-RECINTO-n`. Asi la informacion se corrige en la base sin
  reimprimir las placas de los templos.
- **Mapa dibujado con Canvas:** proyecta latitud y longitud reales sobre el
  lienzo. Evita depender de una API key de Google Maps.
- **El token no se guarda en Room:** vive en `SharedPreferences`, porque es
  configuracion del dispositivo y no informacion del dominio.
- **La app no guarda claves.** `usuario_local` cachea el perfil con la columna
  `clave` vacia: la autenticacion vive en el backend, con BCrypt.
- **`Resultado<T>`:** envuelve exitos y errores para que la interfaz nunca
  reciba una excepcion suelta. Al ser `sealed`, el compilador obliga a cubrir
  los dos casos.

## 8. Limitaciones conocidas

Con su prioridad MoSCoW del documento de historias de usuario:

- **HU14 — sincronizacion (Must), parcial:** sincroniza lecturas con cache, pero
  no hay cola de escrituras pendientes. Una solicitud creada sin conexion no se
  guarda para enviarse despues: se informa que hace falta conexion.
- **HU13 — bloque horario excepcional (Must), parcial:** el visitante los ve en
  la ficha, porque llegan en el detalle del recinto. Falta la interfaz del
  panel para que el encargado los cree; el endpoint existe y la app ya lo
  declara en `ApiSantiagoSacro.registrarBloque()`.
- **HU25 — disponibilidad de guias (Should), parcial:** los guias ahora vienen
  del backend con su idioma y disponibilidad reales. Administrarlos desde la
  app sigue pendiente.
- **HU10 — ubicar un evento en el mapa (Should), parcial:** la cartelera navega
  a la ficha del recinto, pero no centra el mapa en el.
- **HU05 — galeria del recinto (Should):** el backend ya la envia en el campo
  `galeria` del detalle; falta la interfaz que la muestre.
- **HU19 — rutas sugeridas (Should):** no implementada en ninguna de las dos capas.
- **HU29 — publicar avisos (Should):** el backend lo soporta en
  `POST /api/recintos/{id}/avisos`; falta declararlo en la app y la interfaz.
- **HU30 — editar o cancelar un evento (Should):** el backend lo soporta;
  falta la interfaz.
- **Barra inferior con 6 destinos:** Material Design recomienda entre 3 y 5, y
  con 6 las etiquetas mas largas se parten en dos lineas. El arreglo de fondo
  es sacar el QR de la barra y dejarlo como accion dentro del mapa, porque es
  una accion y no un destino.
