package cl.duoc.santiagosacro.data.repository

import cl.duoc.santiagosacro.core.Resultado
import cl.duoc.santiagosacro.core.SesionLocal
import cl.duoc.santiagosacro.core.llamadaSegura
import cl.duoc.santiagosacro.data.local.EventoDao
import cl.duoc.santiagosacro.data.local.RecintoDao
import cl.duoc.santiagosacro.data.remote.ApiSantiagoSacro
import cl.duoc.santiagosacro.data.remote.dto.CambioEstadoPeticion
import cl.duoc.santiagosacro.data.remote.dto.EventoPeticion
import cl.duoc.santiagosacro.data.remote.dto.EventoRespuesta
import cl.duoc.santiagosacro.data.remote.dto.GestionSolicitudPeticion
import cl.duoc.santiagosacro.data.remote.dto.GuiaRespuesta
import cl.duoc.santiagosacro.data.remote.dto.RecintoResumen
import cl.duoc.santiagosacro.data.remote.dto.SolicitudRespuesta

/**
 * Panel del encargado. Todas las operaciones van al backend.
 *
 * Este es el repositorio que mas cambio al integrar, y el cambio es el que
 * mejor resume la entrega: LA AUTORIZACION SE FUE AL SERVIDOR.
 *
 * En la entrega anterior, cada metodo empezaba buscando el correo de la
 * sesion en usuario_local, sacaba de ahi el recinto administrado y comparaba:
 *
 *     val propio = recintoAdministrado()
 *     if (propio != idRecinto) return Resultado.Error("No administra ese recinto")
 *
 * Funcionaba para demostrar la regla, pero no la hacia cumplir: la
 * comparacion corria dentro del telefono, sobre una tabla que el dueno del
 * dispositivo puede editar. Ahora la misma verificacion la hace el backend,
 * en verificarQueAdministra, a partir del JWT que viaja en la cabecera. El
 * telefono ya no decide quien tiene permiso; solo muestra la respuesta.
 *
 * Por eso aqui ya no se leen usuario_local ni solicitud_local: la unica
 * escritura local que queda es refrescar el cache despues de que el servidor
 * confirmo el cambio, para que el mapa no muestre un estado viejo.
 *
 * No hay respaldo sin conexion, y es deliberado: una escritura que nadie
 * autorizo no se puede guardar en ninguna parte.
 */
class EncargadoRepositorio(
    private val api: ApiSantiagoSacro,
    private val recintoDao: RecintoDao,
    private val eventoDao: EventoDao,
    private val sesion: SesionLocal
) {

    /**
     * Los recintos del encargado de la sesion, desde
     * GET /api/encargado/mis-recintos.
     *
     * Aqui se nota una diferencia entre los dos modelos: en el backend la
     * relacion usuario-recinto es N:M a traves de la tabla usuario_recinto, y
     * un encargado puede administrar varios. En la copia local se habia
     * simplificado a una columna nullable en usuario_local, asi que traia uno
     * o ninguno. Al pedirlo al servidor vuelve a ser una lista de verdad.
     */
    suspend fun misRecintos(): Resultado<List<RecintoResumen>> {
        if (!sesion.haySesion) {
            return Resultado.Error("Debe iniciar sesion para abrir el panel")
        }

        return llamadaSegura { api.misRecintos() }
    }

    /**
     * Cambia el estado de apertura con PATCH /api/recintos/{id}/estado.
     *
     * Se usa PATCH y no PUT porque se modifica un solo campo del recinto, no
     * el recurso completo. Es la misma distincion que en Room entre un
     * @Query con UPDATE por columna y un @Update con la entidad entera.
     *
     * Cuando el servidor confirma, se refresca la columna en el cache local
     * con ese mismo @Query. Asi el mapa muestra el estado nuevo incluso si
     * despues se pierde la conexion.
     */
    suspend fun cambiarEstado(idRecinto: Long, estado: String): Resultado<RecintoResumen> {
        val peticion = CambioEstadoPeticion(estado = estado)

        return when (
            val remoto = llamadaSegura { api.cambiarEstado(idRecinto, peticion) }
        ) {
            is Resultado.Exito -> {
                recintoDao.cambiarEstado(idRecinto, remoto.datos.estadoApertura)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> remoto
        }
    }

    /**
     * Publica un evento con POST /api/recintos/{id}/eventos.
     *
     * El id del evento lo asigna el backend. En la entrega anterior habia que
     * calcularlo con COALESCE(MAX(id), 0) + 1 porque la tabla local conserva
     * los ids del servidor y su llave primaria no es autoGenerate; ese calculo
     * desaparecio, que es como debe ser: quien genera un identificador es
     * quien es dueno del dato.
     *
     * El evento confirmado se guarda en el cache para que aparezca en la
     * cartelera sin esperar la siguiente sincronizacion.
     */
    suspend fun publicarEvento(
        idRecinto: Long,
        titulo: String,
        descripcion: String,
        idCategoria: Long,
        fecha: String,
        hora: String
    ): Resultado<EventoRespuesta> {
        val peticion = EventoPeticion(
            titulo = titulo.trim(),
            descripcion = descripcion.trim(),
            idCategoria = idCategoria,
            fechaInicio = fecha,
            horaInicio = hora
        )

        return when (
            val remoto = llamadaSegura { api.publicarEvento(idRecinto, peticion) }
        ) {
            is Resultado.Exito -> {
                eventoDao.guardarTodos(listOf(remoto.datos.aLocal(idCategoria)))
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> remoto
        }
    }

    /**
     * Las solicitudes dirigidas a los recintos del encargado, desde
     * GET /api/encargado/solicitudes.
     *
     * No se cachean: son datos operativos que el encargado necesita frescos.
     * Una solicitud que ya respondio otro turno, mostrada como pendiente,
     * llevaria a responderla dos veces.
     */
    suspend fun solicitudes(): Resultado<List<SolicitudRespuesta>> {
        if (!sesion.haySesion) {
            return Resultado.Error("Debe iniciar sesion para abrir el panel")
        }

        return llamadaSegura { api.solicitudesDelEncargado() }
    }

    /**
     * Los guias voluntarios de un recinto, desde
     * GET /api/encargado/recintos/{id}/guias.
     *
     * En la entrega anterior eran una lista fija escrita en el codigo, porque
     * no tenian tabla local. Ahora salen de guia_voluntario en el backend,
     * con su idioma y su disponibilidad reales. Eso cierra la parte de lectura
     * de la HU25; administrarlos desde la app sigue pendiente.
     */
    suspend fun guias(idRecinto: Long): Resultado<List<GuiaRespuesta>> =
        llamadaSegura { api.guiasDelRecinto(idRecinto) }

    /**
     * Acepta o rechaza una solicitud con PATCH /api/solicitudes/{id}.
     *
     * Las tres validaciones que antes hacia este repositorio ahora las hace
     * el backend, y responde con el codigo correspondiente que llamadaSegura
     * traduce a un mensaje:
     *
     *   403 -> la solicitud no pertenece a un recinto que administre
     *   400 -> la solicitud ya fue respondida
     *   404 -> la solicitud no existe
     *
     * El mensaje que vera el encargado si intenta responder la solicitud de
     * otro templo es "No tiene permiso para esta accion", y esta vez viene del
     * servidor.
     */
    suspend fun gestionar(
        idSolicitud: Long,
        aceptar: Boolean,
        idGuia: Long? = null,
        motivo: String? = null
    ): Resultado<SolicitudRespuesta> {
        val peticion = GestionSolicitudPeticion(
            aceptar = aceptar,
            idGuia = idGuia,
            motivoRechazo = motivo
        )

        return llamadaSegura { api.gestionarSolicitud(idSolicitud, peticion) }
    }
}
