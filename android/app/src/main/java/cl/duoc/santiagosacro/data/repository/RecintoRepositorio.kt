package cl.duoc.santiagosacro.data.repository

import cl.duoc.santiagosacro.core.Geo
import cl.duoc.santiagosacro.core.Resultado
import cl.duoc.santiagosacro.core.llamadaSegura
import cl.duoc.santiagosacro.data.local.EventoDao
import cl.duoc.santiagosacro.data.local.HorarioDao
import cl.duoc.santiagosacro.data.local.RecintoDao
import cl.duoc.santiagosacro.data.local.Sembrador
import cl.duoc.santiagosacro.data.remote.ApiSantiagoSacro
import cl.duoc.santiagosacro.data.remote.dto.RecintoDetalle
import cl.duoc.santiagosacro.data.remote.dto.RecintoResumen

/**
 * Unica fuente de datos de recintos para la interfaz.
 *
 * Trabaja con la estrategia "la red primero, la copia local despues":
 *
 *   1. Pide los datos al backend.
 *   2. Si responde, guarda una copia en Room y devuelve lo que llego.
 *   3. Si no responde, lee la copia guardada y devuelve eso.
 *
 * El servidor es la fuente de verdad y Room es un cache, no un segundo
 * origen de datos que compita con el. Esa es la diferencia con la entrega
 * anterior, donde la tabla local ERA la fuente porque no habia conexion.
 *
 * Las firmas de los metodos no cambiaron en ninguna de las dos entregas, asi
 * que ni los ViewModels ni las pantallas tuvieron que tocarse. Eso es
 * exactamente lo que compra tener una capa de repositorios: la interfaz pide
 * "el listado de recintos" y no sabe, ni necesita saber, si vino de un
 * servidor en Santiago o de un archivo SQLite en el telefono.
 */
class RecintoRepositorio(
    private val api: ApiSantiagoSacro,
    private val dao: RecintoDao,
    private val horarioDao: HorarioDao,
    private val eventoDao: EventoDao,
    private val sembrador: Sembrador
) {

    /** Listado completo, o filtrado por nombre si viene texto de busqueda. */
    suspend fun listar(texto: String? = null): Resultado<List<RecintoResumen>> {
        val busqueda = texto?.trim()?.ifBlank { null }

        return when (val remoto = llamadaSegura { api.listarRecintos(busqueda) }) {
            is Resultado.Exito -> {
                cachearResumenes(remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> listadoLocal(busqueda)
        }
    }

    /**
     * Recintos dentro del radio indicado, del mas cercano al mas lejano.
     *
     * El backend lo resuelve con la formula de Haversine en SQL. Si no hay
     * conexion, el mismo calculo lo hace Geo.distanciaKm sobre la copia
     * local: es una de las ventajas de haber dejado la matematica en una
     * clase propia y sin dependencias de Android.
     */
    suspend fun cercanos(
        latitud: Double,
        longitud: Double,
        radioKm: Double = 5.0
    ): Resultado<List<RecintoResumen>> {

        val remoto = llamadaSegura { api.recintosCercanos(latitud, longitud, radioKm) }

        return when (remoto) {
            is Resultado.Exito -> {
                cachearResumenes(remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> cercanosLocal(latitud, longitud, radioKm)
        }
    }

    /**
     * Ficha completa de un recinto: datos, horario regular, bloques
     * excepcionales, galeria y eventos proximos.
     *
     * Cuando la respuesta llega, se guarda todo: la fila completa del
     * recinto, sus horarios y sus eventos. Por eso una ficha que ya se abrio
     * una vez con conexion queda disponible despues sin red.
     */
    suspend fun detalle(id: Long): Resultado<RecintoDetalle> {
        return when (val remoto = llamadaSegura { api.detalleRecinto(id) }) {
            is Resultado.Exito -> {
                cachearDetalle(remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> detalleLocal(id)
        }
    }

    /** Flujo observable de la tabla local, usado por la pantalla de favoritos. */
    fun observarCache() = dao.observarTodos()

    suspend fun cacheVacio(): Boolean = dao.cantidad() == 0

    // ------------------------------------------------------------ cache

    /**
     * Guarda el resumen del listado sin pisar lo que el resumen no trae.
     *
     * Son dos operaciones y no una por una razon concreta: GET /api/recintos
     * devuelve un RecintoResumen, que no incluye direccion, resena historica
     * ni los datos de patrimonio. Si se guardara con REPLACE, un recinto cuya
     * ficha ya se habia visitado perderia esos campos cada vez que el
     * visitante volviera al mapa.
     *
     *   insertarSiFaltan  -> crea las filas nuevas (con esos campos vacios)
     *   actualizarResumen -> refresca solo las columnas que el resumen trae
     *
     * Es la misma decision que cambiarEstado, pero con varias columnas: un
     * UPDATE por columnas cuando se conoce una parte de la fila, y REPLACE
     * solo cuando se tiene la fila entera.
     */
    private suspend fun cachearResumenes(resumenes: List<RecintoResumen>) {
        if (resumenes.isEmpty()) return

        val ahora = System.currentTimeMillis()

        dao.insertarSiFaltan(resumenes.map { it.aLocalParcial(ahora) })

        resumenes.forEach { resumen ->
            dao.actualizarResumen(
                id = resumen.id,
                nombre = resumen.nombreOficial,
                tipo = resumen.tipo,
                comuna = resumen.comuna,
                latitud = resumen.latitud,
                longitud = resumen.longitud,
                estadoApertura = resumen.estadoApertura,
                fechaSync = ahora
            )
        }
    }

    /**
     * Guarda la ficha completa. Aca si se usa REPLACE para el recinto, porque
     * el detalle trae los doce campos de la tabla.
     *
     * Los horarios se borran antes de insertarse: su id en la tabla local es
     * autoGenerate y el que entrega la API no trae id, asi que sin el borrado
     * cada sincronizacion agregaria otro juego de filas.
     *
     * Los eventos proximos que trae el detalle NO se cachean, por la misma
     * razon por la que el resumen no se guarda con REPLACE: el evento que
     * viaja dentro de la ficha no trae el id de su categoria, asi que
     * guardarlo sobrescribiria con un cero el idCategoria que si dejo bien
     * puesto la sincronizacion de la cartelera, y los chips de filtro
     * dejarian de encontrarlo. De la cartelera se encarga EventoRepositorio,
     * que resuelve el id con el catalogo antes de guardar.
     *
     * Los bloques excepcionales y la galeria tampoco se cachean, pero por otro
     * motivo: no tienen tabla local. Es una limitacion declarada.
     */
    private suspend fun cachearDetalle(detalle: RecintoDetalle) {
        dao.guardarDetalle(detalle.aLocal())

        horarioDao.borrarPorRecinto(detalle.id)
        if (detalle.horarios.isNotEmpty()) {
            horarioDao.guardarTodos(detalle.horarios.map { it.aLocal(detalle.id) })
        }
    }

    // ------------------------------------------------------- respaldo local

    private suspend fun listadoLocal(texto: String?): Resultado<List<RecintoResumen>> {
        sembrador.sembrarSiHaceFalta()

        val filas = if (texto.isNullOrBlank()) {
            dao.listarTodos()
        } else {
            dao.buscarPorNombre(texto.trim())
        }

        return Resultado.Exito(filas.map { it.aResumen() })
    }

    private suspend fun cercanosLocal(
        latitud: Double,
        longitud: Double,
        radioKm: Double
    ): Resultado<List<RecintoResumen>> {
        sembrador.sembrarSiHaceFalta()

        val ordenados = dao.listarTodos()
            .map { fila ->
                val distancia = Geo.distanciaKm(latitud, longitud, fila.latitud, fila.longitud)
                fila.aResumen(distanciaKm = distancia)
            }
            .filter { resumen -> (resumen.distanciaKm ?: Double.MAX_VALUE) <= radioKm }
            .sortedBy { resumen -> resumen.distanciaKm }

        return Resultado.Exito(ordenados)
    }

    /**
     * Ficha armada desde tres tablas locales.
     *
     * Si la fila existe pero nunca se abrio con conexion, los campos que solo
     * vienen en el detalle estan vacios. La ficha contempla ese caso y avisa,
     * en vez de mostrar una linea en blanco.
     */
    private suspend fun detalleLocal(id: Long): Resultado<RecintoDetalle> {
        sembrador.sembrarSiHaceFalta()

        val fila = dao.porId(id)
            ?: return Resultado.Error(
                "No se encontro el recinto. Conectese al servidor para descargar su ficha."
            )

        return Resultado.Exito(
            RecintoDetalle(
                id = fila.idRecinto,
                nombreOficial = fila.nombre,
                tipo = fila.tipo,
                comuna = fila.comuna,
                direccion = fila.direccion,
                latitud = fila.latitud,
                longitud = fila.longitud,
                descripcionHistorica = fila.descripcion,
                santoPatrono = fila.santoPatrono,
                anioConstruccion = fila.anioConstruccion,
                fiestaPrincipal = fila.fiestaPrincipal,
                estadoApertura = fila.estadoApertura,
                horarios = horarioDao.porRecinto(id).map { it.aRespuesta() },
                bloquesExcepcionales = emptyList(),
                galeria = emptyList(),
                eventosProximos = eventoDao.porRecinto(id).map { it.aRespuesta() }
            )
        )
    }
}
