import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/**
 * Datos del keystore para firmar el APK de release.
 *
 * Se leen de android/keystore.properties, que NO esta en el repositorio: ese
 * archivo y el .jks contienen la llave privada con la que se firma la
 * aplicacion. Si se filtran, cualquiera puede publicar una app haciendose
 * pasar por esta; y si se pierden, nunca mas se puede firmar una
 * actualizacion de la misma aplicacion, porque Android exige que todas las
 * versiones lleven la misma firma.
 *
 * El bloque esta protegido con exists() para que el proyecto compile igual en
 * un computador que no tenga el keystore. En ese caso assembleRelease genera
 * un APK sin firmar, y assembleDebug sigue funcionando normalmente.
 */
val archivoFirma = rootProject.file("keystore.properties")

val datosFirma = Properties().apply {
    if (archivoFirma.exists()) {
        archivoFirma.inputStream().use { load(it) }
    }
}

val hayKeystore = archivoFirma.exists() && datosFirma.getProperty("storeFile") != null

android {
    namespace = "cl.duoc.santiagosacro"
    compileSdk = 35

    defaultConfig {
        applicationId = "cl.duoc.santiagosacro"
        minSdk = 24
        targetSdk = 35
        versionCode = 3
        versionName = "3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Direccion del backend.
        //
        // 10.0.2.2 es la direccion con la que el EMULADOR alcanza el localhost
        // del computador: es un alias que traduce el propio emulador, y en un
        // telefono fisico no apunta a ninguna parte.
        //
        // Para instalar el APK en un telefono real hay que comentar la linea
        // de abajo, descomentar la siguiente con la IP local del computador
        // (ipconfig en Windows) y agregar esa misma IP en
        // res/xml/network_security_config.xml. El telefono y el computador
        // deben estar en la misma red, y el firewall de Windows tiene que
        // permitir el puerto 8080.
        buildConfigField("String", "URL_API", "\"http://10.0.2.2:8080/\"")
        // buildConfigField("String", "URL_API", "\"http://192.168.1.10:8080/\"")
    }

    signingConfigs {
        if (hayKeystore) {
            create("release") {
                storeFile = file(datosFirma.getProperty("storeFile"))
                storePassword = datosFirma.getProperty("storePassword")
                keyAlias = datosFirma.getProperty("keyAlias")
                keyPassword = datosFirma.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            if (hayKeystore) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    /**
     * Al compilar en modo release, Gradle ejecuta la tarea lintVitalRelease,
     * que corre las comprobaciones de lint marcadas como fatales y aborta el
     * build si alguna salta. En modo debug esas comprobaciones no se ejecutan.
     *
     * InvalidFragmentVersionForActivityResult es una comprobacion que trae la
     * libreria androidx.activity: cuando ve un registerForActivityResult exige
     * que androidx.fragment sea 1.3.0 o superior, porque las versiones
     * anteriores de FragmentActivity no llamaban a super.onRequestPermissionsResult.
     *
     * Esta aplicacion no usa Fragments en ninguna parte: es Compose con una
     * sola Activity, y no declara ninguna dependencia de androidx.fragment.
     * Al no encontrar version que comparar, la comprobacion marca un error
     * fatal que no corresponde. Es un falso positivo conocido en proyectos
     * construidos solo con Compose.
     *
     * Se desactiva esa comprobacion puntual por su identificador. No se apaga
     * lint, ni se desactiva checkReleaseBuilds, ni se agrega una dependencia
     * de fragments que el proyecto no usa solo para silenciarla.
     */
    lint {
        disable += "InvalidFragmentVersionForActivityResult"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    debugImplementation(libs.androidx.ui.tooling)

    implementation(libs.androidx.navigation.compose)

    // Room: base de datos local
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Retrofit: conexion con el backend
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp.logging)

    // GPS
    implementation(libs.play.services.location)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // Código QR
    implementation(libs.google.code.scanner)
}
