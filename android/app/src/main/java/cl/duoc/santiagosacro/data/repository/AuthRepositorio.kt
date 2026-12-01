package cl.duoc.santiagosacro.data.repository

import cl.duoc.santiagosacro.core.Resultado
import cl.duoc.santiagosacro.core.SesionLocal
import cl.duoc.santiagosacro.core.llamadaSegura
import cl.duoc.santiagosacro.data.local.UsuarioDao
import cl.duoc.santiagosacro.data.local.UsuarioLocal
import cl.duoc.santiagosacro.data.remote.ApiSantiagoSacro
import cl.duoc.santiagosacro.data.remote.dto.AuthRespuesta
import cl.duoc.santiagosacro.data.remote.dto.LoginPeticion
import cl.duoc.santiagosacro.data.remote.dto.RegistroPeticion

/**
 * Autenticacion contra el backend.
 *
 * Es el unico repositorio SIN respaldo local, y es una decision, no una
 * omision: un token de sesion lo tiene que emitir y firmar el servidor. Una
 * validacion hecha dentro del telefono, contra una tabla que el dueno del
 * dispositivo puede leer y modificar, no autoriza nada; solo simula el flujo.
 * En la entrega anterior eso era lo unico posible porque no habia conexion, y
 * el token era el texto "local-" mas el id. Ahora el token es un JWT real,
 * firmado con HS384 por JwtService del backend. El algoritmo lo elige jjwt
 * segun el largo de la clave secreta, no se nombra en el codigo.
 *
 * De ahi se sigue la regla del proyecto: LEER funciona sin conexion, pero
 * INICIAR SESION y ESCRIBIR necesitan servidor.
 *
 * La tabla usuario_local cambia de papel: deja de ser un almacen de
 * credenciales y pasa a ser un cache del perfil. Guarda nombre, rol y el
 * recinto administrado para poder mostrarlos sin red, y nunca la clave: esa
 * vive solo en el backend, cifrada con BCrypt.
 *
 * Las firmas no cambiaron, asi que el AccesoViewModel sigue igual.
 */
class AuthRepositorio(
    private val api: ApiSantiagoSacro,
    private val usuarioDao: UsuarioDao,
    private val sesion: SesionLocal
) {

    /**
     * Inicia sesion contra POST /api/auth/login.
     *
     * El backend compara la clave con BCrypt y, si calza, responde un JWT.
     * El token se guarda en SesionLocal y desde ese momento el interceptor de
     * ClienteRetrofit lo agrega como cabecera Authorization en cada peticion,
     * sin que ningun repositorio tenga que acordarse de hacerlo.
     */
    suspend fun login(correo: String, clave: String): Resultado<AuthRespuesta> {
        val peticion = LoginPeticion(
            correo = correo.trim().lowercase(),
            clave = clave
        )

        return when (val remoto = llamadaSegura { api.login(peticion) }) {
            is Resultado.Exito -> {
                guardarSesion(remoto.datos)
                cachearPerfil(remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> remoto
        }
    }

    /**
     * Registro de visitante contra POST /api/auth/registro.
     *
     * El rol no se envia: lo asigna el backend, que siempre crea VISITANTE.
     * Es la misma regla que ya estaba, pero ahora decidida donde corresponde,
     * porque una peticion se puede modificar y el servidor no.
     *
     * Un correo repetido lo detecta el indice unico de la tabla usuario del
     * backend y vuelve como 400, que llamadaSegura traduce a un mensaje
     * legible.
     */
    suspend fun registrar(
        nombre: String,
        correo: String,
        clave: String
    ): Resultado<AuthRespuesta> {
        val peticion = RegistroPeticion(
            nombre = nombre.trim(),
            correo = correo.trim().lowercase(),
            clave = clave
        )

        return when (val remoto = llamadaSegura { api.registrar(peticion) }) {
            is Resultado.Exito -> {
                guardarSesion(remoto.datos)
                cachearPerfil(remoto.datos)
                Resultado.Exito(remoto.datos)
            }
            is Resultado.Error -> remoto
        }
    }

    fun cerrarSesion() = sesion.cerrar()

    fun haySesion(): Boolean = sesion.haySesion

    fun esEncargado(): Boolean = sesion.esEncargado

    fun nombreUsuario(): String = sesion.nombre ?: "Visitante"

    /**
     * El recinto que administra el usuario de la sesion, leido del cache del
     * perfil. La autorizacion de verdad la hace el backend con el JWT; esto
     * sirve para que el panel sepa que mostrar sin preguntar de nuevo.
     */
    suspend fun recintoAdministrado(): Long? {
        val correo = sesion.correo ?: return null
        return usuarioDao.porCorreo(correo)?.idRecintoAdministrado
    }

    // ------------------------------------------------------------ privados

    private fun guardarSesion(datos: AuthRespuesta) {
        sesion.token = datos.token
        sesion.nombre = datos.nombre
        sesion.correo = datos.correo
        sesion.rol = datos.rol
    }

    /**
     * Guarda el perfil en usuario_local para tenerlo disponible sin red.
     *
     * Pide GET /api/auth/perfil, que responde los recintos administrados; esa
     * informacion no viene en la respuesta del login. Se ejecuta DESPUES de
     * guardarSesion porque el interceptor necesita el token ya guardado para
     * poder firmar esta peticion.
     *
     * La columna clave se escribe vacia a proposito. La tabla ya no autentica
     * a nadie: si guardara la clave en texto plano seria una copia innecesaria
     * de un secreto que el backend protege con BCrypt.
     */
    private suspend fun cachearPerfil(datos: AuthRespuesta) {
        val idRecinto = when (val perfil = llamadaSegura { api.perfil() }) {
            is Resultado.Exito -> perfil.datos.recintosAdministrados.firstOrNull()?.id
            is Resultado.Error -> null
        }

        val existente = usuarioDao.porCorreo(datos.correo)

        if (existente == null) {
            usuarioDao.insertar(
                UsuarioLocal(
                    correo = datos.correo,
                    clave = "",
                    nombre = datos.nombre,
                    rol = datos.rol,
                    idRecintoAdministrado = idRecinto
                )
            )
        } else {
            usuarioDao.actualizar(
                existente.copy(
                    clave = "",
                    nombre = datos.nombre,
                    rol = datos.rol,
                    idRecintoAdministrado = idRecinto ?: existente.idRecintoAdministrado
                )
            )
        }
    }
}
