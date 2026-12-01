package cl.duoc.santiagosacro.data.repository

import cl.duoc.santiagosacro.core.Resultado
import cl.duoc.santiagosacro.core.llamadaSegura
import cl.duoc.santiagosacro.data.local.EventoDao
import cl.duoc.santiagosacro.data.local.Sembrador
import cl.duoc.santiagosacro.data.remote.ApiSantiagoSacro
import cl.duoc.santiagosacro.data.remote.dto.AvisoRespuesta
import cl.duoc.santiagosacro.data.remote.dto.CategoriaRespuesta
import cl.duoc.santiagosacro.data.remote.dto.EventoRespuesta

/**
 * Cartelera, categorias y avisos.
 *
 * Misma estrategia que el repositorio de recintos: la red primero, la copia
 * local como respaldo. Las firmas no cambiaron, asi que el CarteleraViewModel
 * sigue igual que en las dos entregas anteriores.
 */
class EventoRepositorio(
    private val api: ApiSantiagoSacro,
    private val eventoDao: EventoDao,
    private val sembrador: Sembrador
) {

    /**
     * Catalogo de categorias en memoria, para no pedirlo en cada carga.
     *
     * Hace falta porque el evento que entrega la API trae el NOMBRE de la
     * categoria y no su id, pero la tabla local necesita el id para que los
     * chips de filtro puedan consultar. El catalogo cambia muy poco, asi que
     * se pide una vez por sesion y se reutiliza.
     */
    private var catalogo: Map<String, Long>? = null

    /** Toda la cartelera, o solo una categoria si viene el filtro. */
    suspend fun cartelera(idCategoria: Long? = null): Resultado<List<EventoRespuesta>> {
        val remoto = llamadaSegura { api.cartelera(idCategoria = idCategoria) }

        return when (remoto) {
            is Resultado.Exito -> {
                cachearEventos(remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> carteleraLocal(idCategoria)
        }
    }

    /**
     * Las categorias para los chips de filtro.
     *
     * Con conexion salen del catalogo del backend, que es una tabla propia
     * (categoria_evento). Sin conexion se derivan de los eventos guardados con
     * un SELECT DISTINCT, que es como funcionaban en la entrega anterior.
     *
     * La version local tiene una propiedad util: nunca muestra un filtro que
     * no tenga ningun evento detras, porque sale de los eventos mismos.
     */
    suspend fun categorias(): Resultado<List<CategoriaRespuesta>> {
        val remoto = llamadaSegura { api.categorias() }

        if (remoto is Resultado.Exito) {
            catalogo = remoto.datos.associate { it.nombre to it.id }
            return Resultado.Exito(remoto.datos)
        }

        sembrador.sembrarSiHaceFalta()

        val locales = eventoDao.categorias().map { fila ->
            CategoriaRespuesta(id = fila.idCategoria, nombre = fila.categoria)
        }

        return Resultado.Exito(locales)
    }

    /**
     * Avisos vigentes publicados por los encargados.
     *
     * No se cachean a proposito: son informacion que cambia en el momento
     * (un corte de luz, una misa que se adelanta) y mostrar un aviso vencido
     * seria peor que no mostrar ninguno. Sin conexion se devuelve la lista
     * vacia, que el mapa ya contempla.
     */
    suspend fun avisosVigentes(): Resultado<List<AvisoRespuesta>> {
        val remoto = llamadaSegura { api.avisosVigentes() }

        return when (remoto) {
            is Resultado.Exito -> Resultado.Exito(remoto.datos)
            is Resultado.Error -> Resultado.Exito(emptyList<AvisoRespuesta>())
        }
    }

    // ------------------------------------------------------------ cache

    private suspend fun cachearEventos(eventos: List<EventoRespuesta>) {
        if (eventos.isEmpty()) return

        val ids = idsPorNombre()

        eventoDao.guardarTodos(
            eventos.map { evento ->
                evento.aLocal(idCategoria = ids[evento.categoria] ?: 0L)
            }
        )
    }

    /** El catalogo en memoria, y si no esta, el que se pueda reconstruir. */
    private suspend fun idsPorNombre(): Map<String, Long> {
        catalogo?.let { return it }

        val remoto = llamadaSegura { api.categorias() }

        val mapa = if (remoto is Resultado.Exito) {
            remoto.datos.associate { it.nombre to it.id }
        } else {
            eventoDao.categorias().associate { it.categoria to it.idCategoria }
        }

        catalogo = mapa
        return mapa
    }

    // ------------------------------------------------------- respaldo local

    private suspend fun carteleraLocal(idCategoria: Long?): Resultado<List<EventoRespuesta>> {
        sembrador.sembrarSiHaceFalta()

        val filas = if (idCategoria == null) {
            eventoDao.listarTodos()
        } else {
            eventoDao.porCategoria(idCategoria)
        }

        return Resultado.Exito(filas.map { it.aRespuesta() })
    }
}
