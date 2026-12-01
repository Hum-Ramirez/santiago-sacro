package cl.duoc.santiagosacro

import android.app.Application
import cl.duoc.santiagosacro.core.SesionLocal
import cl.duoc.santiagosacro.data.local.BaseDatos
import cl.duoc.santiagosacro.data.local.Sembrador
import cl.duoc.santiagosacro.data.remote.ApiSantiagoSacro
import cl.duoc.santiagosacro.data.remote.ClienteRetrofit
import cl.duoc.santiagosacro.data.repository.*
import cl.duoc.santiagosacro.ubicacion.ServicioUbicacion

/**
 * Contenedor de dependencias hecho a mano.
 * Cumple el mismo papel que Hilt pero sin generacion de codigo,
 * que para el tamano de este MVP es mas simple de explicar y mantener.
 *
 * En esta entrega la aplicacion consume el backend. Cada repositorio recibe
 * el cliente de red y, los que cachean, tambien sus DAO de Room: la API es la
 * fuente de verdad y la base local es el respaldo para seguir funcionando sin
 * conexion.
 *
 * El orden de construccion importa: la sesion primero, porque el cliente de
 * Retrofit necesita leer de ella el token para su interceptor; despues la base
 * de datos; y al final los repositorios, que reciben las dos cosas.
 */
object Contenedor {

    lateinit var sesion: SesionLocal
        private set
    lateinit var baseDatos: BaseDatos
        private set
    lateinit var sembrador: Sembrador
        private set

    /** Cliente de la API REST, con el interceptor que agrega el token JWT. */
    lateinit var api: ApiSantiagoSacro
        private set

    lateinit var authRepositorio: AuthRepositorio
        private set
    lateinit var recintoRepositorio: RecintoRepositorio
        private set
    lateinit var eventoRepositorio: EventoRepositorio
        private set
    lateinit var encargadoRepositorio: EncargadoRepositorio
        private set
    lateinit var rutaRepositorio: RutaRepositorio
        private set
    lateinit var solicitudRepositorio: SolicitudRepositorio
        private set
    lateinit var servicioUbicacion: ServicioUbicacion
        private set

    fun inicializar(app: Application) {
        sesion = SesionLocal(app)
        baseDatos = BaseDatos.obtener(app)
        api = ClienteRetrofit.crear(sesion)

        sembrador = Sembrador(
            recintoDao = baseDatos.recintoDao(),
            usuarioDao = baseDatos.usuarioDao(),
            eventoDao = baseDatos.eventoDao(),
            horarioDao = baseDatos.horarioDao()
        )

        authRepositorio = AuthRepositorio(
            api = api,
            usuarioDao = baseDatos.usuarioDao(),
            sesion = sesion
        )

        recintoRepositorio = RecintoRepositorio(
            api = api,
            dao = baseDatos.recintoDao(),
            horarioDao = baseDatos.horarioDao(),
            eventoDao = baseDatos.eventoDao(),
            sembrador = sembrador
        )

        eventoRepositorio = EventoRepositorio(
            api = api,
            eventoDao = baseDatos.eventoDao(),
            sembrador = sembrador
        )

        encargadoRepositorio = EncargadoRepositorio(
            api = api,
            recintoDao = baseDatos.recintoDao(),
            eventoDao = baseDatos.eventoDao(),
            sesion = sesion
        )

        rutaRepositorio = RutaRepositorio(
            baseDatos.rutaDao(),
            baseDatos.favoritoDao()
        )

        solicitudRepositorio = SolicitudRepositorio(
            api = api,
            solicitudDao = baseDatos.solicitudDao(),
            sesion = sesion
        )

        servicioUbicacion = ServicioUbicacion(app)
    }
}

class SantiagoSacroApp : Application() {

    override fun onCreate() {
        super.onCreate()
        Contenedor.inicializar(this)
    }
}
