package com.lastwave.app.shots

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.lastwave.app.MainActivity
import com.lastwave.app.playback.PlayableTrack
import com.lastwave.app.ui.navigation.Screen
import com.lastwave.app.ui.shell.MainTab
import com.lastwave.app.widget.wave.WaveWidgetNavigation
import dagger.hilt.android.EntryPointAccessors
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThemeShots {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val auto = inst.uiAutomation
    private val context = inst.targetContext
    private val app = EntryPointAccessors.fromApplication(context.applicationContext, ShotAccess::class.java)
    private val out = File(context.getExternalFilesDir(null), "shots").apply { mkdirs() }

    private fun rest(ms: Long) = SystemClock.sleep(ms)
    private fun shell(line: String) = auto.executeShellCommand(line).close()

    private fun shot(name: String, wait: Long = 900) {
        rest(wait)
        val full = auto.takeScreenshot() ?: return
        val small = Bitmap.createScaledBitmap(full.copy(Bitmap.Config.ARGB_8888, false), full.width / 2, full.height / 2, true)
        File(out, "$name.jpg").outputStream().use { small.compress(Bitmap.CompressFormat.JPEG, 88, it) }
    }

    private fun find(node: AccessibilityNodeInfo?, words: String): AccessibilityNodeInfo? {
        if (node == null) return null
        if (node.text?.toString().equals(words, true) || node.contentDescription?.toString().equals(words, true)) return node
        return (0 until node.childCount).firstNotNullOfOrNull { find(node.getChild(it), words) }
    }

    private fun click(vararg words: String): Boolean {
        for (word in words) {
            var node = find(auto.rootInActiveWindow, word)
            while (node != null && !node.isClickable) node = node.parent
            if (node?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
        }
        return false
    }

    private fun back() { shell("input keyevent 4"); rest(900) }
    private fun scroll() { shell("input swipe 500 1500 500 500 350"); rest(1100) }
    private fun tab(tab: MainTab) { app.routes().tabRequests.tryEmit(tab); rest(1100) }
    private fun open(route: String) { inst.runOnMainSync { app.routes().navigateTo(route) }; rest(1500) }

    private fun player(name: String, whole: Boolean) {
        WaveWidgetNavigation.requestOpen()
        rest(1600)
        shot(name)
        if (whole) {
            if (click("Lyrics", "Show lyrics", "Open lyrics")) { shot("$name-lyrics", 1500); back() }
            WaveWidgetNavigation.requestOpen()
            rest(1800)
            if (click("Queue", "Up next", "Open queue", "Show queue")) { shot("$name-queue", 1300); back() }
            WaveWidgetNavigation.requestOpen()
            rest(1500)
        }
        back()
    }

    @Test
    fun shoot() {
        val names = InstrumentationRegistry.getArguments().getString("themes")
        assumeTrue(names != null)
        inst.startActivitySync(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        rest(6000)
        for (i in 0 until 5) { if (click("Continue as Guest")) break; rest(1500) }
        rest(3000)
        calm()
        shot("0-start")
        val songs = listOf("Midnight Drive" to "Neon Harbour", "Paper Lanterns" to "Mira Vale", "Northern Lines" to "The Long Exit", "Static Bloom" to "Ohm & Ivy")
        val covers = context.filesDir.listFiles { f -> f.name.startsWith("car-cover") }.orEmpty().sorted()
        val tracks = songs.mapIndexed { i, (title, artist) ->
            PlayableTrack(
                title, artist, "Coastline", Uri.fromFile(covers[i % covers.size]).toString(),
                playbackUrl = Uri.fromFile(File(context.filesDir, "car-song-${i * 2}.wav")).toString(), playbackMimeType = "audio/wav", durationMs = 180_000,
            )
        }
        inst.runOnMainSync { app.player().playQueue(tracks) }
        rest(2500)
        inst.runOnMainSync { app.player().seekTo(48_000) }
        for (id in names!!.split(',')) runCatching { theme(id) }.onFailure { File(out, "$id-error.txt").writeText(it.stackTraceToString()) }
    }

    /** The app's own pop-ups would lie over every picture. */
    private fun calm() = repeat(4) {
        if (!click("Close") && !click("OK, thanks")) click("Don't show again", "Don\u2019t show again")
        rest(900)
    }

    private fun theme(id: String) {
        val skins = app.skins()
        runBlocking { skins.import(Uri.fromFile(File(context.filesDir, "themes/$id.lwp"))) }
        val manifest = JSONObject(File(context.filesDir, "skins/$id/skin.json").readText())
        inst.runOnMainSync { skins.wear(id) }
        rest(2500)
        calm()
        tab(MainTab.FEED)
        shot("$id-1home")
        scroll(); shot("$id-2home")
        scroll(); scroll(); shot("$id-3home")
        repeat(4) { shell("input swipe 500 1600 500 200 90"); rest(350) }
        shot("$id-4home-end", 1500)
        if (manifest.optJSONArray("settings")?.toString()?.contains("pagesset") == true) runBlocking { skins.setSetting(id, "pagesset", "all") }
        tab(MainTab.PLAYLISTS); shot("$id-5library")
        scroll(); shot("$id-5library2")
        calm()
        tab(MainTab.STATS); shot("$id-6stats")
        open(Screen.Search.createRoute()); shot("$id-7search"); back(); back()
        open(Screen.Settings.route); shot("$id-8settings"); back()
        tab(MainTab.FEED)
        val pages = manifest.optJSONArray("pages")
        for (i in 0 until (pages?.length() ?: 0)) {
            val page = pages!!.getJSONObject(i)
            if (!page.has("replace")) { open(Screen.SkinPage.createRoute(page.getString("id"))); shot("$id-9page-${page.getString("id")}"); back() }
        }
        val players = manifest.optJSONArray("players")
        val all = listOfNotNull(manifest.optJSONObject("player")?.let { "main" to it }) +
            List(players?.length() ?: 0) { players!!.getJSONObject(it).let { p -> p.getString("id") to p } }
        all.forEachIndexed { n, (pid, spec) ->
            val variants = spec.optJSONArray("variants")
            // Each player shows a different sub-style, so most palettes are seen once.
            val at = if ((variants?.length() ?: 0) > 0) variants!!.getJSONObject((n * 2) % variants.length()).getString("id") else null
            if (players != null) runBlocking { skins.setPlayer(id, pid, at) }
            rest(1200)
            player("$id-p$n-$pid", whole = n == 0)
            if (n == 0) calm()
            if (n > 0) { tab(MainTab.FEED); shot("$id-q$n-home-$at") }
        }
    }
}
