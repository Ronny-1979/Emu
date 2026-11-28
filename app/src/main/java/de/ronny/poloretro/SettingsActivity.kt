package de.ronny.poloretro

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import java.io.File
import kotlin.concurrent.thread

/** Einstellungen, nach Themen sortiert: Spiele, Titelbilder, Controller, Bild und Ton, Spielen, N64, Sicherung, Fehlersuche. */
class SettingsActivity : Activity() {
    private lateinit var prefs: Prefs
    private lateinit var paths: AppPaths
    private lateinit var box: LinearLayout

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) FullScreen.apply(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        paths = AppPaths(this)
        DiagLog.init(this)
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Ui.BG)
            isFillViewport = true
        }
        box = Ui.vertical(this).apply {
            val p = Ui.dp(this@SettingsActivity, 18)
            setPadding(p, Ui.dp(this@SettingsActivity, 10), p, p)
        }
        scroll.addView(box)
        setContentView(scroll)
        FullScreen.apply(this)
        rebuild()
    }

    private fun rebuild() {
        box.removeAllViews()

        val header = Ui.horizontal(this)
        header.addView(Ui.label(this, "Einstellungen", 28f, Ui.ACCENT, true), Ui.weight())
        header.addView(Ui.button(this, "Fertig", onClick = { finish() }))
        box.addView(header)

        // ---- 1. Spiele holen und verwalten
        section("Spiele")
        note("Spiele kommen per USB-Stick aufs Radio. Sie werden kopiert, danach wird der Stick nicht mehr gebraucht.")
        action("USB-Import: Spiele vom Stick auf das Radio kopieren") { openMain(MainActivity.ACTION_IMPORT) }
        action("Ordner selbst auswählen (z. B. Roms auf dem Stick)") { openMain(MainActivity.ACTION_PICK) }
        action("Spiele löschen (je Konsole, einzeln oder alle)") { openMain(MainActivity.ACTION_DELETE) }

        // ---- 2. Titelbilder
        section("Titelbilder")
        toggle("Automatisch laden (wenn das Radio online ist)", prefs.autoCovers) { prefs.autoCovers = it }
        action("Titelbilder jetzt laden") { downloadCovers() }
        note("Ein Bild wird nur gefunden, wenn der Dateiname dem üblichen Spielnamen entspricht, z. B. \"Super Mario World (USA).sfc\".")

        // ---- 3. Controller und Steuerung
        section("Controller")
        action("Tasten belegen (Steuerung)") { startActivity(Intent(this, ControllerActivity::class.java)) }
        toggle("Controller 2 wie Controller 1 verwenden (aus, wenn zwei Spieler spielen)", prefs.pad2AsPad1) { prefs.pad2AsPad1 = it }
        toggle("Rütteln (Controller vibriert, ab dem nächsten Spielstart)", prefs.rumble) { prefs.rumble = it }
        toggle("Mega Drive: 6-Tasten-Controller statt 3 Tasten", prefs.genesis6) { prefs.genesis6 = it }

        // ---- 4. Bild und Ton
        section("Bild und Ton")
        choice("Bildfilter", arrayOf("Standard (weich)", "Scharf", "CRT-Röhre", "LCD-Raster"), prefs.shader) { prefs.shader = it }
        note("Der Filter lässt sich im Spielmenü pro Spiel ändern.")
        choice("Bildformat", arrayOf("Original des Spiels", "4:3 (wie früher am Fernseher)", "Ganzer Bildschirm (gestreckt)"), prefs.aspectMode) { prefs.aspectMode = it }
        note("Das Bildformat gilt ab dem nächsten Spielstart.")
        toggle("Ton", prefs.soundOn) { prefs.soundOn = it }
        toggle("Bilder pro Sekunde anzeigen (zur Fehlersuche)", prefs.showFps) { prefs.showFps = it }

        // ---- 5. Spielverhalten
        section("Beim Spielen")
        toggle("Beim Start dort weitermachen, wo ich aufgehört habe", prefs.autoResume) { prefs.autoResume = it }
        toggle("Zurückspulen: L2 halten, etwa 10 Sekunden zurück (nicht N64)", prefs.rewind) { prefs.rewind = it }
        toggle("Run-Ahead: Tasten wirken ein Bild früher, weniger Verzögerung (nicht N64)", prefs.runAhead) { prefs.runAhead = it }
        note("Zurückspulen und Run-Ahead gelten ab dem nächsten Spielstart. Beide brauchen etwas Rechenleistung.")

        // ---- 6. Nintendo 64
        section("Nintendo 64 (gilt ab dem nächsten Spielstart)")
        choice("Auflösung", arrayOf("640x480 (schnell)", "960x720", "1280x960 (am schärfsten, braucht viel Leistung)"), prefs.n64Resolution) { prefs.n64Resolution = it }
        toggle("Bildverdopplung (ruhigeres Bild bei niedriger Leistung)", prefs.n64FrameDuping) { prefs.n64FrameDuping = it }
        choice("Steckmodul im Controller", arrayOf("Speicherkarte (Controller Pak)", "Rüttelmodul (Rumble Pak)", "Keins"), prefs.n64Pak) { prefs.n64Pak = it }
        note("Ein N64-Controller nimmt nur ein Modul auf. Spiele, die auf der Speicherkarte sichern, brauchen die Speicherkarte.")

        // ---- 7. Spielstände
        section("Spielstände sichern")
        note("Spielstände liegen immer auf dem Radio. Hier sicherst du sie auf den USB-Stick und holst sie von dort zurück.")
        action("Auf USB-Stick sichern") { backup() }
        action("Vom USB-Stick zurückholen") { restore() }

        // ---- 8. Hilfe bei Problemen
        section("Fehlersuche")
        note("Das Protokoll hilft, wenn etwas nicht klappt, zum Beispiel der Stick nicht erkannt wird. Du kannst es mir per Mail oder Teilen schicken.")
        action("Controller neu suchen") {
            val n = PadInput.countPads()
            DiagLog.add("Controller neu suchen: $n gefunden. " + PadInput.describeDevices())
            toast(if (n > 0) "Controller gefunden: $n" else "Kein Controller gemeldet. Stick kurz ziehen und wieder anstecken")
        }
        action("Protokoll anzeigen") { showLog() }
        action("Protokoll teilen / per Mail senden") { shareLog() }
        action("Protokoll auf USB-Stick speichern") { exportLog() }
        action("Protokoll löschen") {
            DiagLog.clear()
            toast("Protokoll gelöscht")
        }

        // ---- Alte gemerkte Ordner (nur wenn es welche gibt)
        val folders = prefs.libraryFolders()
        if (folders.isNotEmpty()) {
            section("Gemerkte Ordner (alt)")
            note("Diese Ordner wurden früher für \"Vom Stick spielen\" gemerkt. Entferne sie, wenn du die Spiele aufs Radio kopiert hast.")
            for (f in folders) {
                val row = Ui.horizontal(this)
                row.addView(Ui.label(this, f, 15f, Ui.TEXT), Ui.weight())
                row.addView(Ui.button(this, "Entfernen", Ui.DANGER, onClick = {
                    prefs.removeLibraryFolder(f)
                    rebuild()
                }))
                box.addView(row, margins())
            }
        }

        section("Über")
        note("Zockpit ${BuildConfig.VERSION_NAME}\nKerne: snes9x, Genesis Plus GX, Mupen64Plus-Next, FCEUmm, Gambatte, mGBA (libretro, GPL) über LibretroDroid.")
    }

    /** Knopf für eine Aktion. */
    private fun action(title: String, onClick: () -> Unit) {
        box.addView(Ui.button(this, title, onClick = onClick), margins())
    }

    /** Zur Startseite wechseln und dort eine Aktion starten. */
    private fun openMain(actionName: String) {
        startActivity(
            Intent(this, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_ACTION, actionName)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        )
        finish()
    }

    // ---------------------------------------------------------------- Bausteine

    private fun margins(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            topMargin = Ui.dp(this@SettingsActivity, 8)
        }

    private fun section(title: String) {
        box.addView(Ui.label(this, title, 18f, Ui.ACCENT, true).apply {
            setPadding(0, Ui.dp(this@SettingsActivity, 22), 0, Ui.dp(this@SettingsActivity, 2))
        })
    }

    private fun note(text: String) {
        box.addView(Ui.label(this, text, 14f, Ui.MUTED).apply {
            setPadding(0, Ui.dp(this@SettingsActivity, 4), 0, 0)
        })
    }

    private fun toast(text: String) = android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_LONG).show()

    private fun toggle(title: String, value: Boolean, onChange: (Boolean) -> Unit) {
        var state = value
        lateinit var b: Button
        fun text() = title + ":  " + if (state) "An" else "Aus"
        b = Ui.button(this, text(), onClick = {
            state = !state
            onChange(state)
            b.text = text()
        })
        box.addView(b, margins())
    }

    private fun choice(title: String, options: Array<String>, value: Int, onChange: (Int) -> Unit) {
        var index = value.coerceIn(0, options.size - 1)
        lateinit var b: Button
        fun text() = title + ":  " + options[index]
        b = Ui.button(this, text(), onClick = {
            index = (index + 1) % options.size
            onChange(index)
            b.text = text()
        })
        box.addView(b, margins())
    }

    private fun slider(title: String, min: Int, max: Int, value: Int, unit: String, onChange: (Int) -> Unit) {
        val label = Ui.label(this, "$title: $value$unit", 16f, Ui.TEXT)
        val bar = SeekBar(this).apply {
            this.max = max - min
            progress = value.coerceIn(min, max) - min
            isFocusable = true
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val v = min + progress
                    label.text = "$title: $v$unit"
                    if (fromUser) onChange(v)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        box.addView(label, margins())
        box.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 44)))
    }

    // ---------------------------------------------------------------- Titelbilder

    private fun downloadCovers() {
        val progressText = TextView(this).apply {
            text = "Suche Spiele ..."
            textSize = 16f
            setTextColor(Ui.TEXT)
            setPadding(Ui.dp(this@SettingsActivity, 24), Ui.dp(this@SettingsActivity, 16), Ui.dp(this@SettingsActivity, 24), Ui.dp(this@SettingsActivity, 8))
        }
        val cancel = java.util.concurrent.atomic.AtomicBoolean(false)
        val dialog = Ui.dialog(this).setTitle("Titelbilder laden").setView(progressText).setCancelable(false)
            .setNegativeButton("Abbrechen") { _, _ -> cancel.set(true) }.show()
        thread {
            val result = try {
                val games = RomLibrary(this).scan()
                val downloader = CoverDownloader(paths)
                downloader.run(games, true, 500, { done, total, title ->
                    runOnUiThread { progressText.text = if (title.isEmpty()) "Fertig" else "$done von $total\n$title" }
                }, { cancel.get() })
            } catch (t: Throwable) {
                DiagLog.add("Titelbilder: ${t.javaClass.simpleName}: ${t.message}")
                null
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                dialog.dismiss()
                val msg = when {
                    result == null -> "Fehlgeschlagen. Details im Protokoll."
                    result.errors > 0 && result.found == 0 -> "Keine Verbindung zum Server. Ist das Radio online?"
                    else -> "${result.found} Bilder geladen, ${result.missing} beim Server nicht vorhanden" +
                        (if (result.errors > 0) ", ${result.errors} Netzfehler" else "") +
                        (if (result.cancelled) " (abgebrochen)" else "") + "."
                }
                toast(msg)
            }
        }
    }

    // ---------------------------------------------------------------- Sicherung

    private fun firstStickRoot(): File? {
        if (!UsbImport.hasAllFilesAccess()) {
            Ui.dialog(this)
                .setMessage("Für den USB-Stick braucht Zockpit die Berechtigung \"Zugriff auf alle Dateien\". Du kannst sie in den Einstellungen über \"USB-Import\" erteilen.")
                .setPositiveButton("OK", null)
                .show()
            return null
        }
        val root = UsbImport.candidateRoots(this).firstOrNull()
        if (root == null) toast("Kein USB-Stick gefunden. Bitte einstecken und erneut versuchen.")
        return root
    }

    private fun backup() {
        val root = firstStickRoot() ?: return
        val out = File(File(root, UsbImport.STICK_FOLDER), SaveBackup.FILE_NAME)
        toast("Sichere Spielstände ...")
        thread {
            val result = try {
                SaveBackup.export(paths.baseDir, paths.saveRoots.map { it.name }, out)
            } catch (t: Throwable) {
                DiagLog.add("Sicherung: ${t.javaClass.simpleName}: ${t.message}")
                -1
            }
            runOnUiThread {
                if (isFinishing) return@runOnUiThread
                when {
                    result < 0 -> toast("Sicherung fehlgeschlagen. Details im Protokoll.")
                    result == 0 -> toast("Es gibt noch keine Spielstände zum Sichern.")
                    else -> toast("$result Dateien gesichert: ${out.absolutePath}")
                }
            }
        }
    }

    private fun restore() {
        val root = firstStickRoot() ?: return
        val zip = File(File(root, UsbImport.STICK_FOLDER), SaveBackup.FILE_NAME)
        if (!zip.isFile) {
            toast("Keine Sicherung gefunden (${SaveBackup.FILE_NAME} im Ordner ${UsbImport.STICK_FOLDER}).")
            return
        }
        Ui.dialog(this)
            .setMessage("Spielstände vom Stick einspielen? Gleichnamige Spielstände im Radio werden überschrieben.")
            .setPositiveButton("Einspielen") { _, _ ->
                thread {
                    val result = try {
                        SaveBackup.restore(zip, paths.baseDir, paths.saveRoots.map { it.name }.toSet())
                    } catch (t: Throwable) {
                        DiagLog.add("Wiederherstellung: ${t.javaClass.simpleName}: ${t.message}")
                        -1
                    }
                    runOnUiThread {
                        if (isFinishing) return@runOnUiThread
                        if (result < 0) toast("Einspielen fehlgeschlagen. Details im Protokoll.")
                        else toast("$result Dateien eingespielt.")
                    }
                }
            }
            .setNegativeButton("Abbrechen", null)
            .show()
    }

    // ---------------------------------------------------------------- Protokoll

    private fun showLog() {
        val text = DiagLog.text().ifEmpty { "(leer)" }
        val view = TextView(this).apply {
            this.text = text
            textSize = 12f
            setTextColor(Ui.TEXT)
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(Ui.dp(this@SettingsActivity, 16), Ui.dp(this@SettingsActivity, 8), Ui.dp(this@SettingsActivity, 16), Ui.dp(this@SettingsActivity, 8))
            setTextIsSelectable(true)
        }
        val sv = ScrollView(this).apply {
            addView(view)
            post { fullScroll(View.FOCUS_DOWN) }
        }
        Ui.dialog(this).setTitle("Protokoll").setView(sv)
            .setPositiveButton("Schließen", null)
            .setNeutralButton("Teilen / Mail") { _, _ -> shareLog() }
            .show()
    }

    /** Öffnet die Android-Teilen-Auswahl (Mail, Nachrichten, ...) mit dem Protokoll als Text. */
    private fun shareLog() {
        val text = DiagLog.text().ifEmpty { "(leer)" }.takeLast(200_000)
        val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(android.content.Intent.EXTRA_SUBJECT, "Zockpit Protokoll (Version ${BuildConfig.VERSION_NAME})")
            putExtra(android.content.Intent.EXTRA_TEXT, text)
        }
        try {
            startActivity(android.content.Intent.createChooser(send, "Protokoll senden"))
        } catch (_: Throwable) {
            toast("Keine App zum Teilen gefunden. Bitte \"auf USB-Stick speichern\" nutzen.")
        }
    }

    private fun exportLog() {
        val file = UsbImport.exportText(this, "PoloRetro_Protokoll.txt", DiagLog.text())
        toast(if (file != null) "Gespeichert: ${file.absolutePath}" else "Kein beschreibbarer USB-Stick gefunden.")
    }
}
