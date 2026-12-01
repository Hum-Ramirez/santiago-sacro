package cl.duoc.santiagosacro.data.repository

import cl.duoc.santiagosacro.data.local.EventoLocal
import cl.duoc.santiagosacro.data.local.HorarioLocal
import cl.duoc.santiagosacro.data.local.RecintoLocal
import cl.duoc.santiagosacro.data.local.SolicitudLocal
import cl.duoc.santiagosacro.data.remote.dto.EventoRespuesta
import cl.duoc.santiagosacro.data.remote.dto.HorarioRespuesta
import cl.duoc.santiagosacro.data.remote.dto.RecintoDetalle
import cl.duoc.santiagosacro.data.remote.dto.RecintoResumen
import cl.duoc.santiagosacro.data.remote.dto.SolicitudRespuesta

/**
 * Camino inverso a MapeadoresLocales.kt: traduce lo que LLEGA del backend a
 * filas de Room, para poder guardarlo en cache.
 *
 * Los dos archivos juntos son la frontera entre los dos modelos relacionales
 * del proyecto. El del servidor esta normalizado (14 tablas, con llaves
 * foraneas hacia categoria_evento, tipo_recinto y usuario_recinto). El del
 * telefono esta desnormalizado a proposito (7 tablas, con el nombre de la
 * categoria y del recinto copiados como texto), porque una pantalla movil
 * necesita una consulta y no tres joins.
 *
 * Hay un detalle importante en el recinto: el listado de la API devuelve
 * menos campos que los que exige la tabla local. GET /api/recintos entrega un
 * RecintoResumen sin direccion, sin resena historica y sin los datos de
 * patrimonio; esos solo vienen en el RecintoDetalle de un recinto puntual.
 * Por eso hay dos mapeadores de recinto y no uno, y por eso el repositorio
 * guarda el resumen con un UPDATE por columnas en vez de reemplazar la fila.
 */

/**
 * Fila completa, construida desde el detalle de un recinto.
 * Trae los doce campos, asi que se puede guardar con REPLACE sin perder nada.
 */
internal fun RecintoDetalle.aLocal(ahora: Long = System.currentTimeMillis()) = RecintoLocal(
    idRecinto = id,
    nombre = nombreOficial,
    tipo = tipo,
    comuna = comuna,
    direccion = direccion,
    latitud = latitud,
    longitud = longitud,
    estadoApertura = estadoApertura,
    descripcion = descripcionHistorica,
    santoPatrono = santoPatrono,
    anioConstruccion = anioConstruccion,
    fiestaPrincipal = fiestaPrincipal,
    fechaSync = ahora
)

/**
 * Fila incompleta, construida desde el resumen del listado.
 *
 * Los cinco campos que el resumen no trae quedan vacios. Esta version SOLO
 * se usa para crear una fila que todavia no existe: si la fila ya esta en la
 * tabla, el repositorio actualiza columna por columna para no pisar los datos
 * de patrimonio que pudo haber guardado una visita previa a la ficha.
 */
internal fun RecintoResumen.aLocalParcial(ahora: Long = System.currentTimeMillis()) = RecintoLocal(
    idRecinto = id,
    nombre = nombreOficial,
    tipo = tipo,
    comuna = comuna,
    direccion = "",
    latitud = latitud,
    longitud = longitud,
    estadoApertura = estadoApertura,
    descripcion = "",
    santoPatrono = "",
    anioConstruccion = 0,
    fiestaPrincipal = "",
    fechaSync = ahora
)

/**
 * El horario que entrega la API no trae el id del recinto, porque viaja
 * dentro del detalle de ese recinto. Al bajar a la tabla local, que es plana,
 * hay que pasarselo: en horario_local la relacion 1:N se sostiene en la
 * columna idRecinto.
 *
 * Tampoco trae id propio, y en la tabla local el id es autoGenerate. Por eso
 * el repositorio borra los horarios del recinto antes de insertar los nuevos,
 * en vez de usar REPLACE: con ids generados, REPLACE duplicaria las filas.
 */
internal fun HorarioRespuesta.aLocal(idRecinto: Long) = HorarioLocal(
    idRecinto = idRecinto,
    diaSemana = diaSemana,
    nombreDia = nombreDia,
    horaApertura = horaApertura,
    horaCierre = horaCierre
)

/**
 * El evento de la API trae el nombre de la categoria, no su id, porque para
 * mostrar la cartelera el nombre basta. La tabla local necesita el id para
 * que los chips de filtro puedan consultar por categoria, asi que el
 * repositorio lo resuelve antes con el catalogo y lo pasa aca.
 */
internal fun EventoRespuesta.aLocal(idCategoria: Long) = EventoLocal(
    id = id,
    titulo = titulo,
    fechaInicio = fechaInicio,
    horaInicio = horaInicio,
    idCategoria = idCategoria,
    categoria = categoria,
    idRecinto = idRecinto,
    nombreRecinto = nombreRecinto
)

/**
 * La solicitud se guarda con el id que asigno el servidor, no con uno
 * generado por Room. Asi la copia local y el registro del backend hablan del
 * mismo objeto y se puede refrescar con REPLACE.
 *
 * El correo del solicitante y la fecha de creacion no viajan en la respuesta:
 * el primero lo sabe la sesion y el segundo es el momento de la sincronizacion.
 */
internal fun SolicitudRespuesta.aLocal(
    correoSolicitante: String,
    ahora: Long = System.currentTimeMillis()
) = SolicitudLocal(
    id = id,
    idRecinto = idRecinto,
    nombreRecinto = nombreRecinto,
    correoSolicitante = correoSolicitante,
    fechaVisita = fechaVisita,
    horaVisita = horaVisita,
    tamanoGrupo = tamanoGrupo,
    contacto = contacto,
    estado = estado,
    guiaAsignado = guiaAsignado,
    motivoRechazo = motivoRechazo,
    fechaSolicitud = ahora
)
