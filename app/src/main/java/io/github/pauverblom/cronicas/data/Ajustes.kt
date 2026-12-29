package io.github.pauverblom.cronicas.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("ajustes")

class AjustesRepository(private val context: Context) {
    private val temaKey = stringPreferencesKey("tema")
    private val modoKey = stringPreferencesKey("modo")
    private val acentoKey = intPreferencesKey("acento")
    private val marcoKey = intPreferencesKey("marco")
    private val fondoKey = intPreferencesKey("fondo")
    private val novedadesKey = stringPreferencesKey("novedades_vistas")
    private val estucheKey = stringPreferencesKey("estuche")
    private val sinCampanaKey = stringSetPreferencesKey("sin_campana")

    val ajustes: Flow<AjustesApp> = context.dataStore.data.map { prefs ->
        val p = ColoresTema.PREDETERMINADOS
        AjustesApp(
            // «Desde retrato» ya no es un tema de toda la app (ahora es de cada ficha)
            tema = Tema.DE_LA_APP.firstOrNull { it.name == prefs[temaKey] } ?: Tema.PERGAMINO_OSCURO,
            modo = Modo.entries.firstOrNull { it.name == prefs[modoKey] } ?: Modo.SISTEMA,
            colores = ColoresTema(prefs[acentoKey] ?: p.acento, prefs[marcoKey] ?: p.marco, prefs[fondoKey] ?: p.fondo)
        )
    }

    /** La última versión cuyas novedades se han visto (ver Novedades), o null si ninguna. */
    val novedadesVistas: Flow<String?> = context.dataStore.data.map { it[novedadesKey] }

    suspend fun setNovedadesVistas(version: String) = context.dataStore.edit { it[novedadesKey] = version }

    /** Los personajes (su id en este dispositivo) que siguen sin campaña a propósito: al abrirlos ya no se pregunta. */
    val sinCampana: Flow<Set<String>> = context.dataStore.data.map { it[sinCampanaKey].orEmpty() }

    suspend fun setSinCampana(pid: Long) = context.dataStore.edit { it[sinCampanaKey] = it[sinCampanaKey].orEmpty() + pid.toString() }

    /** La paleta, los colores y los grosores de escribir a mano (ver Estuche), o null si nunca se han cambiado. */
    val estuche: Flow<String?> = context.dataStore.data.map { it[estucheKey] }

    suspend fun setEstuche(texto: String) = context.dataStore.edit { it[estucheKey] = texto }

    suspend fun setTema(t: Tema) = context.dataStore.edit { it[temaKey] = t.name }
    suspend fun setModo(m: Modo) = context.dataStore.edit { it[modoKey] = m.name }
    suspend fun setColores(c: ColoresTema) = context.dataStore.edit {
        it[acentoKey] = c.acento
        it[marcoKey] = c.marco
        it[fondoKey] = c.fondo
    }
}
