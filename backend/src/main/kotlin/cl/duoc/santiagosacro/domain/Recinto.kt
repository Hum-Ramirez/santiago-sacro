package cl.duoc.santiagosacro.domain

import jakarta.persistence.*

@Entity
@Table(name = "recinto")
class Recinto(

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_recinto")
    var id: Long? = null,

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "id_tipo", nullable = false)
    var tipo: TipoRecinto? = null,

    @Column(name = "nombre_oficial", nullable = false, length = 160)
    var nombreOficial: String = "",

    @Column(name = "descripcion_historica", length = 2000)
    var descripcionHistorica: String = "",

    @Column(name = "direccion", nullable = false, length = 200)
    var direccion: String = "",

    @Column(name = "latitud", nullable = false)
    var latitud: Double = 0.0,

    @Column(name = "longitud", nullable = false)
    var longitud: Double = 0.0,

    @Column(name = "comuna", nullable = false, length = 80)
    var comuna: String = "",

    @Enumerated(EnumType.STRING)
    @Column(name = "estado_apertura", nullable = false, length = 20)
    var estadoApertura: EstadoApertura = EstadoApertura.CERRADO,

    // ---- datos de patrimonio ----
    // Se incorporaron primero en la copia local de la aplicacion y faltaban
    // en el servidor. Al integrar las dos partes, el modelo del backend tiene
    // que ser el que manda: si estos campos no existieran aqui, el detalle que
    // viaja a la app llegaria sin ellos y la ficha mostraria lineas vacias.

    @Column(name = "santo_patrono", length = 120)
    var santoPatrono: String = "",

    @Column(name = "anio_construccion")
    var anioConstruccion: Int = 0,

    @Column(name = "fiesta_principal", length = 120)
    var fiestaPrincipal: String = "",

    @OneToMany(mappedBy = "recinto", cascade = [CascadeType.ALL], orphanRemoval = true)
    var recursos: MutableList<RecursoMultimedia> = mutableListOf(),

    @OneToMany(mappedBy = "recinto", cascade = [CascadeType.ALL], orphanRemoval = true)
    var horarios: MutableList<HorarioRegular> = mutableListOf(),

    @OneToMany(mappedBy = "recinto", cascade = [CascadeType.ALL], orphanRemoval = true)
    var bloques: MutableList<BloqueExcepcional> = mutableListOf()
)
