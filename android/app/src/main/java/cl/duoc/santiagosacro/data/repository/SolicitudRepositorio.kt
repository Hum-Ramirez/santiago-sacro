package cl.duoc.santiagosacro.data.repository

import cl.duoc.santiagosacro.core.Resultado
import cl.duoc.santiagosacro.core.SesionLocal
import cl.duoc.santiagosacro.core.llamadaSegura
import cl.duoc.santiagosacro.data.local.SolicitudDao
import cl.duoc.santiagosacro.data.local.SolicitudLocal
import cl.duoc.santiagosacro.data.remote.ApiSantiagoSacro
import cl.duoc.santiagosacro.data.remote.dto.SolicitudPeticion
import cl.duoc.santiagosacro.data.remote.dto.SolicitudRespuesta

/**
 * Solicitudes de guia voluntario, lado del visitante.
 *
 * Es el unico lugar donde el visitante escribe algo que no es solo suyo: la
 * crea el visitante y la responde el encargado del recinto. Por eso la
 * escritura va siempre al servidor, nunca a la copia local.
 *
 * El motivo es concreto. Una solicitud guardada solo en el telefono no le
 * llega a nadie: el encargado la consulta desde su propia sesion, en otro
 * dispositivo. Guardarla local y mostrar "enviada" seria mentirle al usuario.
 * La lectura si tiene respaldo, porque ahi el riesgo es al reves: mostrar el
 * ultimo estado conocido es mejor que mostrar una pantalla vacia.
 */
class SolicitudRepositorio(
    private val api: ApiSantiagoSacro,
    private val solicitudDao: SolicitudDao,
    private val sesion: SesionLocal
) {

    /**
     * Crea una solicitud contra POST /api/recintos/{id}/solicitudes-guia.
     *
     * Las validaciones se hacen antes de salir a la red, aunque el backend
     * las repita. No es duplicar logica por descuido: validar en el cliente
     * le da al usuario una respuesta inmediata y le ahorra una peticion, y
     * validar en el servidor es lo que efectivamente protege los datos,
     * porque una peticion se puede falsificar y el servidor no.
     *
     * El parametro nombreRecinto ya no viaja: el backend lo resuelve desde el
     * id. Se conserva en la firma para que el SolicitudViewModel no cambie.
     */
    suspend fun solicitar(
        idRecinto: Long,
        nombreRecinto: String,
        fechaVisita: String,
        horaVisita: String,
        tamanoGrupo: Int,
        contacto: String
    ): Resultado<Unit> {

        if (!sesion.haySesion) {
            return Resultado.Error("Debe iniciar sesion para solicitar un guia")
        }

        if (fechaVisita.isBlank() || horaVisita.isBlank()) {
            return Resultado.Error("Indique la fecha y la hora de la visita")
        }

        if (tamanoGrupo <= 0) {
            return Resultado.Error("El grupo debe tener al menos una persona")
        }

        if (contacto.isBlank()) {
            return Resultado.Error("Indique un telefono o correo de contacto")
        }

        val peticion = SolicitudPeticion(
            fechaVisita = fechaVisita.trim(),
            horaVisita = horaVisita.trim(),
            tamanoGrupo = tamanoGrupo,
            contacto = contacto.trim()
        )

        return when (val remoto = llamadaSegura { api.solicitarGuia(idRecinto, peticion) }) {
            is Resultado.Exito -> Resultado.Exito(Unit)
            is Resultado.Error -> remoto
        }
    }

    /**
     * Las solicitudes del usuario de la sesion, con su estado actual.
     *
     * Se piden a GET /api/solicitudes/mias y se guardan en la copia local
     * reemplazando las anteriores del mismo correo. El borrado previo importa:
     * si el encargado elimino una solicitud en el servidor, no debe quedar
     * viva en el telefono.
     */
    suspend fun misSolicitudes(): Resultado<List<SolicitudRespuesta>> {
        val correo = sesion.correo
            ?: return Resultado.Error("Debe iniciar sesion para ver sus solicitudes")

        return when (val remoto = llamadaSegura { api.misSolicitudes() }) {
            is Resultado.Exito -> {
                cachear(correo, remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> Resultado.Exito(
                solicitudDao.porSolicitante(correo).map { it.aRespuesta() }
            )
        }
    }

    fun haySesion(): Boolean = sesion.haySesion

    private suspend fun cachear(correo: String, solicitudes: List<SolicitudRespuesta>) {
        solicitudDao.borrarPorSolicitante(correo)

        if (solicitudes.isNotEmpty()) {
            val ahora = System.currentTimeMillis()
            solicitudDao.guardarTodas(solicitudes.map { it.aLocal(correo, ahora) })
        }
    }

    companion object {
        const val PENDIENTE = "PENDIENTE"
        const val ACEPTADA = "ACEPTADA"
        const val RECHAZADA = "RECHAZADA"
    }
}

/** Traduce la fila local al mismo DTO que devuelve el backend. */
internal fun SolicitudLocal.aRespuesta() = SolicitudRespuesta(
    id = id,
    idRecinto = idRecinto,
    nombreRecinto = nombreRecinto,
    fechaVisita = fechaVisita,
    horaVisita = horaVisita,
    tamanoGrupo = tamanoGrupo,
    contacto = contacto,
    estado = estado,
    guiaAsignado = guiaAsignado,
    motivoRechazo = motivoRechazo
)
