package org.fossify.home.helpers

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.util.Log
import org.fossify.home.extensions.config
import org.fossify.home.extensions.homeScreenGridItemsDB
import org.fossify.home.extensions.istVerwaltetesRosenwegTelefon
import org.fossify.home.models.HomeScreenGridItem

/**
 * Rosenweg: App-Symbol "Abmelden" der Geraete-App auf der Startseite (Stefan 13.12.2026:
 * der Abmeldeknopf in der Benachrichtigung muss erst aufgeklappt werden, ein App-Symbol ist besser).
 *
 * Die Geraete-App schaltet das Symbol ein, solange jemand am geteilten Telefon angemeldet ist,
 * und beim Abmelden wieder aus. Hier nur abgleichen: eingeschaltet und noch nicht auf der
 * Startseite -> ins Dock (erste freie Stelle; die Kamera steht unten rechts), ist es voll, auf die
 * erste Seite oben rechts neben die Uhr; ausgeschaltet -> von der Startseite weg.
 */
object RosenwegAbmeldeSymbol {
    private const val TAG = "RosenwegAbmelden"
    const val PAKET = "ch.rosenweg4303.telefon"
    const val KLASSE = "org.sipdroid.sipua.rosenweg.AbmeldenSymbol"

    /** Ist das Symbol eingeschaltet (nur dann liefert Android es als Launcher-Eintrag)? */
    private fun eingeschaltet(c: Context): Boolean = try {
        val la = c.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        la.getActivityList(PAKET, Process.myUserHandle()).any { it.name == KLASSE }
    } catch (_: Exception) {
        false
    }

    /** Im Hintergrund aufrufen (Datenbank). */
    fun abgleichen(c: Context) {
        try {
            if (!c.istVerwaltetesRosenwegTelefon()) return
            val db = c.homeScreenGridItemsDB
            val alle = db.getAllItems()
            val vorhanden = alle.filter { it.packageName == PAKET && it.activityName == KLASSE }
            if (!eingeschaltet(c)) {
                vorhanden.forEach { it.id?.let { id -> db.deleteItemById(id) } }
                if (vorhanden.isNotEmpty()) Log.i(TAG, "Abmelde-Symbol von der Startseite entfernt")
                return
            }
            if (vorhanden.isNotEmpty()) return
            val spalten = c.config.homeColumnCount
            val zeilen = c.config.homeRowCount
            val oben = alle.filter { it.parentId == null }
            // 1. Dock (auf jeder Seite sichtbar), 2. erste Seite oben rechts (neben der Uhr), 3. erste freie Stelle
            // letzte Dock-Stelle bleibt der Kamera (rosenwegStandard)
            val dockFrei = (0 until spalten - 1).firstOrNull { s -> oben.none { it.docked && it.left == s } }
            val stelle: Pair<Int, Int> = if (dockFrei != null) Pair(dockFrei, zeilen - 1) else {
                fun frei(s: Int, z: Int) = oben.none { !it.docked && it.page == 0 && s in it.left..it.right && z in it.top..it.bottom }
                (0 until zeilen - 1).asSequence().flatMap { z -> (spalten - 1 downTo 0).asSequence().map { s -> Pair(s, z) } }
                    .firstOrNull { frei(it.first, it.second) } ?: run {
                    Log.w(TAG, "Kein Platz fuer das Abmelde-Symbol")
                    return
                }
            }
            val (spalte, zeile) = stelle
            db.insert(
                HomeScreenGridItem(
                    id = null, left = spalte, top = zeile, right = spalte, bottom = zeile, page = 0,
                    packageName = PAKET, activityName = KLASSE, title = "Abmelden", type = ITEM_TYPE_ICON,
                    className = "", widgetId = -1, shortcutId = "", icon = null, docked = dockFrei != null, parentId = null
                )
            )
            Log.i(TAG, "Abmelde-Symbol abgelegt: Spalte $spalte, Zeile $zeile" + if (dockFrei != null) " (Dock)" else "")
        } catch (e: Exception) {
            Log.w(TAG, "Abmelde-Symbol: $e")
        }
    }
}
