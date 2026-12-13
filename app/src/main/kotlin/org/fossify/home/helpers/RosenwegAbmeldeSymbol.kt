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

    /** Im Hintergrund aufrufen (Datenbank). Fehler nur loggen: die Startseite soll trotzdem kommen. */
    @Suppress("TooGenericExceptionCaught")
    fun abgleichen(c: Context) {
        if (!c.istVerwaltetesRosenwegTelefon()) return
        try {
            val alle = c.homeScreenGridItemsDB.getAllItems()
            val vorhanden = alle.filter { it.packageName == PAKET && it.activityName == KLASSE }
            when {
                !eingeschaltet(c) -> entfernen(c, vorhanden)
                vorhanden.isEmpty() -> ablegen(c, alle)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Abmelde-Symbol: $e")
        }
    }

    /** Stelle (Spalte, Zeile, im Dock) fuer das Symbol, oder null, wenn alles belegt ist. */
    private fun stelle(c: Context, alle: List<HomeScreenGridItem>): Triple<Int, Int, Boolean>? {
        val spalten = c.config.homeColumnCount
        val zeilen = c.config.homeRowCount
        val oben = alle.filter { it.parentId == null }
        // 1. Dock (auf jeder Seite sichtbar; die letzte Stelle bleibt der Kamera, rosenwegStandard)
        val dock = (0 until spalten - 1).firstOrNull { s -> oben.none { it.docked && it.left == s } }
        if (dock != null) return Triple(dock, zeilen - 1, true)
        // 2. erste Seite, von oben rechts her (neben der Uhr)
        val seite = oben.filter { !it.docked && it.page == 0 }
        fun frei(s: Int, z: Int) = seite.none { s in it.left..it.right && z in it.top..it.bottom }
        for (z in 0 until zeilen - 1) {
            val s = (spalten - 1 downTo 0).firstOrNull { frei(it, z) }
            if (s != null) return Triple(s, z, false)
        }
        return null
    }

    private fun entfernen(c: Context, vorhanden: List<HomeScreenGridItem>) {
        vorhanden.mapNotNull { it.id }.forEach { c.homeScreenGridItemsDB.deleteItemById(it) }
        if (vorhanden.isNotEmpty()) Log.i(TAG, "Abmelde-Symbol von der Startseite entfernt")
    }

    private fun ablegen(c: Context, alle: List<HomeScreenGridItem>) {
        val (spalte, zeile, imDock) = stelle(c, alle) ?: run {
            Log.w(TAG, "Kein Platz fuer das Abmelde-Symbol")
            return
        }
        c.homeScreenGridItemsDB.insert(
            HomeScreenGridItem(
                id = null, left = spalte, top = zeile, right = spalte, bottom = zeile, page = 0,
                packageName = PAKET, activityName = KLASSE, title = "Abmelden", type = ITEM_TYPE_ICON,
                className = "", widgetId = -1, shortcutId = "", icon = null, docked = imDock, parentId = null
            )
        )
        Log.i(TAG, "Abmelde-Symbol abgelegt: Spalte $spalte, Zeile $zeile" + if (imDock) " (Dock)" else "")
    }
}
