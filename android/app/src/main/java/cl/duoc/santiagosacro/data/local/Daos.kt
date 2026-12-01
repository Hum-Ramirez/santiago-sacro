package cl.duoc.santiagosacro.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface RecintoDao {

    @Query("SELECT * FROM recinto_local ORDER BY nombre ASC")
    fun observarTodos(): Flow<List<RecintoLocal>>

    @Query("SELECT * FROM recinto_local WHERE idRecinto = :id")
    suspend fun porId(id: Long): RecintoLocal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarTodos(recintos: List<RecintoLocal>)

    @Query("SELECT COUNT(*) FROM recinto_local")
    suspend fun cantidad(): Int

    // ---- agregados para trabajar sin backend ----

    @Query("SELECT * FROM recinto_local ORDER BY nombre ASC")
    suspend fun listarTodos(): List<RecintoLocal>

    @Query("SELECT * FROM recinto_local WHERE nombre LIKE '%' || :texto || '%' ORDER BY nombre ASC")
    suspend fun buscarPorNombre(texto: String): List<RecintoLocal>

    @Query("SELECT * FROM recinto_local WHERE idRecinto IN (:ids) ORDER BY nombre ASC")
    suspend fun porIds(ids: List<Long>): List<RecintoLocal>

    @Query("UPDATE recinto_local SET estadoApertura = :estado WHERE idRecinto = :id")
    suspend fun cambiarEstado(id: Long, estado: String)

    // ---- agregados para cachear lo que llega de la API ----

    /**
     * Crea solo las filas que todavia no existen.
     *
     * IGNORE en vez de REPLACE porque el listado de la API trae un resumen
     * incompleto: si la fila ya estaba, reemplazarla borraria la direccion, la
     * resena y los datos de patrimonio que guardo una visita previa a la ficha.
     */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertarSiFaltan(recintos: List<RecintoLocal>)

    /**
     * Refresca solo las columnas que el resumen de la API si trae.
     *
     * Es la otra mitad de insertarSiFaltan: juntas forman un upsert que
     * actualiza lo que cambio sin tocar lo que el resumen no conoce. Misma
     * logica que cambiarEstado, aplicada a varias columnas en vez de una.
     */
    @Query(
        "UPDATE recinto_local SET nombre = :nombre, tipo = :tipo, comuna = :comuna, " +
            "latitud = :latitud, longitud = :longitud, estadoApertura = :estadoApertura, " +
            "fechaSync = :fechaSync WHERE idRecinto = :id"
    )
    suspend fun actualizarResumen(
        id: Long,
        nombre: String,
        tipo: String,
        comuna: String,
        latitud: Double,
        longitud: Double,
        estadoApertura: String,
        fechaSync: Long
    )

    /** Guarda la fila completa que viene del detalle. Aca REPLACE si es correcto. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarDetalle(recinto: RecintoLocal)
}

@Dao
interface FavoritoDao {

    @Query("SELECT * FROM favorito")
    fun observarFavoritos(): Flow<List<Favorito>>

    @Query("SELECT EXISTS(SELECT 1 FROM favorito WHERE idRecinto = :id)")
    fun esFavorito(id: Long): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun marcar(favorito: Favorito)

    @Query("DELETE FROM favorito WHERE idRecinto = :id")
    suspend fun desmarcar(id: Long)
}

@Dao
interface RutaDao {

    @Query("SELECT * FROM parada_ruta ORDER BY orden ASC")
    fun observarParadas(): Flow<List<ParadaRuta>>

    @Query("SELECT COALESCE(MAX(orden), 0) FROM parada_ruta")
    suspend fun ultimoOrden(): Int

    @Insert
    suspend fun agregar(parada: ParadaRuta)

    @Query("DELETE FROM parada_ruta WHERE id = :id")
    suspend fun quitar(id: Long)

    @Query("DELETE FROM parada_ruta")
    suspend fun vaciar()

    @Query("SELECT EXISTS(SELECT 1 FROM parada_ruta WHERE idRecinto = :idRecinto)")
    suspend fun yaEstaEnLaRuta(idRecinto: Long): Boolean
}

@Dao
interface UsuarioDao {

    @Query("SELECT * FROM usuario_local WHERE correo = :correo")
    suspend fun porCorreo(correo: String): UsuarioLocal?

    @Insert
    suspend fun insertar(usuario: UsuarioLocal)

    @Query("SELECT COUNT(*) FROM usuario_local")
    suspend fun cantidad(): Int

    @Update
    suspend fun actualizar(usuario: UsuarioLocal)

    @Delete
    suspend fun eliminar(usuario: UsuarioLocal)
}

@Dao
interface EventoDao {

    @Query("SELECT * FROM evento_local ORDER BY fechaInicio ASC, horaInicio ASC")
    suspend fun listarTodos(): List<EventoLocal>

    @Query(
        "SELECT * FROM evento_local WHERE idCategoria = :idCategoria " +
            "ORDER BY fechaInicio ASC, horaInicio ASC"
    )
    suspend fun porCategoria(idCategoria: Long): List<EventoLocal>

    @Query("SELECT DISTINCT idCategoria, categoria FROM evento_local ORDER BY categoria ASC")
    suspend fun categorias(): List<CategoriaLocal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarTodos(eventos: List<EventoLocal>)

    @Query("SELECT COUNT(*) FROM evento_local")
    suspend fun cantidad(): Int

    // ---- agregados para el panel del encargado ----

    @Query("SELECT * FROM evento_local WHERE idRecinto = :idRecinto ORDER BY fechaInicio ASC")
    suspend fun porRecinto(idRecinto: Long): List<EventoLocal>

    @Query("SELECT COALESCE(MAX(id), 0) FROM evento_local")
    suspend fun ultimoId(): Long

    @Insert
    suspend fun insertar(evento: EventoLocal)
}

@Dao
interface SolicitudDao {

    @Insert
    suspend fun insertar(solicitud: SolicitudLocal)

    /** Las solicitudes de un visitante, para que siga su estado. */
    @Query("SELECT * FROM solicitud_local WHERE correoSolicitante = :correo ORDER BY id DESC")
    suspend fun porSolicitante(correo: String): List<SolicitudLocal>

    /** Las solicitudes que le llegan al encargado de un recinto. */
    @Query("SELECT * FROM solicitud_local WHERE idRecinto = :idRecinto ORDER BY id DESC")
    suspend fun porRecinto(idRecinto: Long): List<SolicitudLocal>

    @Query("SELECT * FROM solicitud_local WHERE id = :id")
    suspend fun porId(id: Long): SolicitudLocal?

    /**
     * Aceptar o rechazar cambia varios campos de la misma fila (el estado, el
     * guia asignado, el motivo), asi que aca si conviene @Update con la
     * entidad completa en vez de un UPDATE por columna.
     */
    @Update
    suspend fun actualizar(solicitud: SolicitudLocal)

    // ---- agregados para cachear lo que llega de la API ----

    /**
     * Refresca la copia local de las solicitudes del visitante.
     *
     * REPLACE es seguro porque la respuesta del backend trae la fila completa
     * y conserva el id del servidor: no hay campos que se puedan perder.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarTodas(solicitudes: List<SolicitudLocal>)

    /**
     * Limpia las solicitudes de un visitante antes de volver a guardarlas.
     *
     * Evita que quede una solicitud que el encargado ya elimino en el
     * servidor: la copia local se reconstruye completa en cada sincronizacion.
     */
    @Query("DELETE FROM solicitud_local WHERE correoSolicitante = :correo")
    suspend fun borrarPorSolicitante(correo: String)
}

@Dao
interface HorarioDao {

    @Query("SELECT * FROM horario_local WHERE idRecinto = :idRecinto ORDER BY diaSemana ASC")
    suspend fun porRecinto(idRecinto: Long): List<HorarioLocal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardarTodos(horarios: List<HorarioLocal>)

    @Query("SELECT COUNT(*) FROM horario_local")
    suspend fun cantidad(): Int

    // ---- agregado para cachear lo que llega de la API ----

    /**
     * Borra los horarios de un recinto antes de guardar los nuevos.
     *
     * Hace falta porque el id de horario_local es autoGenerate y el horario
     * que entrega la API no trae id: con REPLACE no habria nada que reemplazar
     * y cada sincronizacion agregaria siete filas mas. Borrar e insertar deja
     * siempre un solo juego de horarios por recinto.
     */
    @Query("DELETE FROM horario_local WHERE idRecinto = :idRecinto")
    suspend fun borrarPorRecinto(idRecinto: Long)
}
