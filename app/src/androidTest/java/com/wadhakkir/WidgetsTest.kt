package com.wadhakkir

import android.app.Notification
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import android.view.View.MeasureSpec
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.theme.WaDhakkirTheme
import com.wadhakkir.feature.hijri.data.DayDisplay
import com.wadhakkir.feature.hijri.data.PhoneWidget
import com.wadhakkir.feature.prayer.domain.PrayerName
import com.wadhakkir.feature.today.domain.DayTime
import com.wadhakkir.feature.today.domain.NextTime
import com.wadhakkir.feature.today.domain.UpcomingPrayer
import com.wadhakkir.feature.widget.PhoneLines
import com.wadhakkir.feature.widget.PhoneRuler
import com.wadhakkir.feature.widget.PhoneScreen
import com.wadhakkir.feature.widget.PhoneState
import com.wadhakkir.feature.widget.WidgetSize
import com.wadhakkir.feature.widget.WidgetViews
import com.wadhakkir.feature.widget.WidgetsContent
import com.wadhakkir.feature.worship.data.WorshipLibraryStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The widgets as Android itself inflates them, in every size and with large letters, the line of the lock screen, and the page that adds them. */
@RunWith(AndroidJUnit4::class)
class WidgetsTest {
    @get:Rule
    val rule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val times = mapOf(DayTime.FAJR to 321, DayTime.SUNRISE to 412, DayTime.DHUHR to 721, DayTime.ASR to 887, DayTime.MAGHRIB to 1025, DayTime.ISHA to 1109)
    private val longest = "انوِ بدراستك طلب العلم النافع؛ فمن سلك طريقًا يلتمس فيه علمًا سهّل الله له طريقًا إلى الجنة."
    private val dawn = PhoneState(
        20_819, "٢٣ رجب ١٤٤٨ هـ", "باقٍ على رمضان ٣٨ يومًا", line = "الحمد لله رب العالمين", dhikr = "سبحان الله وبحمده", times = times, nowMinute = 373,
        next = NextTime(DayTime.SUNRISE, 412, 39, tomorrow = false, UpcomingPrayer(PrayerName.DHUHR, 721, 348, tomorrow = false)),
        nextAtMs = System.currentTimeMillis() + 39 * 60_000, done = setOf(PrayerName.FAJR),
    )
    /** The widest time of all: a long counter and the name of tomorrow's prayer. */
    private val night = dawn.copy(
        next = NextTime(DayTime.FAJR, 321, 11 * 60, tomorrow = true, UpcomingPrayer(PrayerName.FAJR, 321, 11 * 60, tomorrow = true)),
        nextAtMs = System.currentTimeMillis() + 11 * 3_600_000, ramadan = "باقٍ على رمضان ٣٨ يومًا (موعد متوقع)",
    )

    private fun texts(v: View): List<TextView> = when {
        v.visibility != View.VISIBLE -> emptyList()
        v is TextView -> listOf(v)
        v is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    private fun contextOf(letters: Float, dark: Boolean): Context = context.createConfigurationContext(
        Configuration(context.resources.configuration).apply {
            fontScale = letters
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or (if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO)
        },
    )

    /** The widget laid out as a launcher does it, at exactly this size. [home]: the home screen, when its letters are others than they were for the app. */
    private fun laid(c: Context, widget: PhoneWidget, s: PhoneState, size: WidgetSize, home: Context = c): View {
        val px = c.resources.displayMetrics.density
        val root = WidgetViews.draw(c, widget, s, size).apply(home, FrameLayout(home))
        root.measure(MeasureSpec.makeMeasureSpec((size.width * px).toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec((size.height * px).toInt(), MeasureSpec.EXACTLY))
        root.layout(0, 0, root.measuredWidth, root.measuredHeight)
        return root
    }

    private fun drawn(widget: PhoneWidget, s: PhoneState, size: WidgetSize): List<String> {
        var out = emptyList<String>()
        rule.runOnUiThread { out = texts(laid(context, widget, s, size)).map { it.text.toString() } }
        return out
    }

    /** Why a text is not whole where it stands; null when every letter is there. */
    private fun cut(root: View, t: TextView): String? {
        val l = t.layout ?: return "not laid out"
        val at = Rect(0, 0, t.width, t.height).also { (root as ViewGroup).offsetDescendantRectToMyCoords(t, it) }
        return when {
            (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } -> "has …"
            l.getLineEnd(l.lineCount - 1) != t.text.length -> "ends early"
            t.maxLines in 1 until l.lineCount -> "${l.lineCount} rows"
            l.height > t.height - t.paddingTop - t.paddingBottom -> "too high: ${l.height} in ${t.height}"
            (0 until l.lineCount).any { l.getLineMax(it) > t.width + 1 } -> "too wide"
            (0 until l.lineCount - 1).any { !t.text[l.getLineEnd(it) - 1].isWhitespace() } -> "a broken word"
            at.top < 0 || at.bottom > root.height || at.left < 0 || at.right > root.width -> "outside: $at in ${root.width} x ${root.height}"
            else -> null
        }
    }

    private fun save(root: View, name: String) {
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        val picture = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(picture))
        File(folder).mkdirs()
        File(folder, "widget-$name.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun nothingIsCutInAnySizeWithAnyLetters() {
        val wrong = ArrayList<String>()
        val seen = HashSet<String>()
        // From the smallest that the widgets allow to a whole screen; 4 x 2 places of a Pixel and of a Samsung among them.
        val sizes = listOf(110, 146, 180, 220, 250, 292, 348, 411, 600).flatMap { w -> listOf(40, 56, 70, 86, 102, 117, 160, 216, 360).map { h -> WidgetSize(w.toFloat(), h.toFloat()) } }
        // The colours of the night change no size, so there only the pictures are drawn.
        for (letters in listOf(1f, 1.3f)) for (dark in listOf(false, true)) {
            val c = contextOf(letters, dark)
            val ruler = PhoneRuler(c)
            val lines = PhoneLines.of(WorshipLibraryStore.current(c), emptyList(), 12 * 60).first { longest in it.forms }.forms + "من أسماء الله: المصور"
            for (size in if (dark) PICTURES else sizes) for ((state, name) in listOf(dawn to "dawn", night to "night", dawn.copy(next = null, times = emptyMap()) to "no-city")) {
                // The longest sentence that has room here, as the app chooses it.
                val s = state.copy(line = lines.firstOrNull { WidgetViews.hasRoom(it, listOf(size), state, ruler) } ?: lines.last(), dhikr = if (WidgetViews.dhikrHasRoom(longest, listOf(size), ruler)) longest else "سبحان الله")
                // A size at a time: a phone that gets no answer for five seconds ends the app.
                rule.runOnUiThread {
                    for (widget in PhoneWidget.entries) {
                        val root = laid(c, widget, s, size)
                        val all = texts(root)
                        all.filter { it.text.isNotEmpty() }.forEach { t -> cut(root, t)?.let { wrong += "${widget.name} ${size.width}x${size.height} letters $letters $name «${t.text}» $it" } }
                        if (widget == PhoneWidget.NEXT) {
                            val said = all.map { it.text.toString() }
                            seen += listOf("ramadan" to s.ramadan, "date" to s.hijri, "line" to s.line).filter { it.second in said }.joinToString("+") { it.first }
                            // The sentence has two rows at most, and letters that are read easily.
                            all.firstOrNull { it.text.toString() == s.line }?.let { t -> if (t.lineCount > 2 || t.textSize < 13f * c.resources.displayMetrics.scaledDensity) wrong += "$size letters $letters: ${t.lineCount} rows of ${t.textSize}" }
                            if (size.width >= 250 && size.height >= 117 && s.line !in said) wrong += "$size letters $letters $name: no sentence"
                        }
                        if (size in PICTURES && name == "dawn") save(root, "${widget.name}-${size.width.toInt()}x${size.height.toInt()}-$letters-${if (dark) "dark" else "light"}")
                    }
                }
            }
        }
        // One of each kind, so that the message names them all.
        assertTrue("${wrong.size}: " + wrong.distinctBy { w -> w.substringBefore(' ') + w.substringAfterLast('»') }.take(14), wrong.isEmpty())
        assertTrue("$seen", seen.containsAll(listOf("ramadan+date+line", "date+line", "line", "")))
    }

    /** The home screen draws the old widget with the new letters before the app hears of them: a sentence lost its last words then. */
    @Test
    fun largerLettersOfThePhoneTakeNoWordAway() {
        val wrong = ArrayList<String>()
        val small = contextOf(1f, false)
        val ruler = PhoneRuler(small)
        for (letters in listOf(1.3f, 2f)) for (size in PICTURES) for (widget in PhoneWidget.entries) rule.runOnUiThread {
            val s = night.copy(line = if (WidgetViews.hasRoom(longest, listOf(size), night, ruler)) longest else night.line, dhikr = if (WidgetViews.dhikrHasRoom(longest, listOf(size), ruler)) longest else night.dhikr)
            val root = laid(small, widget, s, size, contextOf(letters, false))
            texts(root).filter { it.text.isNotEmpty() }.forEach { t -> cut(root, t)?.let { wrong += "$widget $size $letters «${t.text}» $it" } }
        }
        assertTrue("${wrong.size}: ${wrong.take(8)}", wrong.isEmpty())
    }

    @Test
    fun everyWidgetSaysWhatItShould() {
        drawn(PhoneWidget.NEXT, dawn, WidgetSize(348f, 216f)).let { t -> assertEquals(listOf("الشروق ٦:٥٢", "باقٍ", "٢٣ رجب ١٤٤٨ هـ", "باقٍ على رمضان ٣٨ يومًا", "الحمد لله رب العالمين"), t.filterNot { ':' in it && it.none { c -> c in 'ء'..'ي' } }) }
        drawn(PhoneWidget.PRAYERS, dawn, WidgetSize(348f, 117f)).let { t ->
            assertTrue("$t", "١ من ٥" in t && "الشروق" in t)
            assertEquals("only what was marked has a tick", 1, t.count { it == "✓" })
        }
        assertTrue("سبحان الله وبحمده" in drawn(PhoneWidget.DHIKR, dawn, WidgetSize(180f, 56f)))
        assertTrue("without a city", "٢٣ رجب ١٤٤٨ هـ" in drawn(PhoneWidget.NEXT, dawn.copy(next = null, times = emptyMap()), WidgetSize(348f, 117f)))
    }

    @Test
    fun theLockScreenHasThePrayerTheWholeSentenceAndTheDateAlone() {
        val s = dawn.copy(lock = "من أسماء الله: المصور", lockWhole = "المصور: يعطي كل مخلوق صورته وهيئته")
        val said = DayDisplay.lockScreenLine(context, s).extras
        assertEquals("الشروق ٦:٥٢", said.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals(s.lock, said.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(s.lockWhole, said.getCharSequence(Notification.EXTRA_BIG_TEXT).toString())
        assertEquals("the Hijri date and nothing else", s.hijri, said.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
    }

    /** Every sentence that the app may choose for the lock screen, in Android's own layout of a notification that is not expanded. */
    @Test
    fun theSentenceOfTheLockScreenIsNotCutInItsRow() {
        val width = context.resources.configuration.screenWidthDp
        val chosen = PhoneLines.of(WorshipLibraryStore.current(context), emptyList(), 12 * 60).flatMap { it.forms }.distinct().filter { DayDisplay.hasLockRow(context, it) }
        assertTrue("${chosen.size}", chosen.size > 30)
        for (line in chosen) rule.runOnUiThread {
            val root = Notification.Builder.recoverBuilder(context, DayDisplay.lockScreenLine(context, night.copy(lock = line, lockWhole = line))).createContentView().apply(context, FrameLayout(context))
            root.measure(MeasureSpec.makeMeasureSpec(((width - 32) * context.resources.displayMetrics.density).toInt(), MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(0, MeasureSpec.UNSPECIFIED))
            root.layout(0, 0, root.measuredWidth, root.measuredHeight)
            val shown = texts(root).first { it.text.toString() == line }
            val l = shown.layout
            assertTrue("$line: ${l.lineCount} rows, ${l.getLineMax(0)} in ${shown.width} of ${l.ellipsizedWidth}, ${l.getEllipsisCount(0)} letters away, ${l.getLineEnd(0)} of ${line.length}, letters of ${shown.textSize}: ${android.text.Layout.getDesiredWidth(line, shown.paint)} wide", (0 until l.lineCount).none { l.getEllipsisCount(it) > 0 } && l.getLineEnd(l.lineCount - 1) == line.length && l.getLineMax(0) <= shown.width + 1)
        }
    }

    /** Every five minutes for two days, with the library and the database of the app: nothing ends it, and the next round is always set. */
    @Test
    fun fiveHundredRoundsDoNotEndTheApp() = runBlocking {
        val display = (context.applicationContext as WaDhakkirApp).container.dayDisplay
        val before = display.settings.value
        display.update(before.copy(lockScreen = true))
        repeat(500) { display.refresh(PhoneScreen.entries.toSet()) }
        display.update(before)
    }

    @Test
    fun onePressAsksForAWidgetAndOnlyAPlacedOneIsCalledAdded() {
        val did = mutableListOf<String>()
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                WaDhakkirTheme(darkTheme = false) { WidgetsContent(setOf(PhoneWidget.PRAYERS), help = true, lockScreen = false, onAdd = { did += it.name }, onLockScreen = { did += "lock $it" }) }
            }
        }
        rule.onNodeWithTag("add_NEXT").performClick()
        rule.onNodeWithTag("lock_screen").performScrollTo().performClick()
        rule.onNodeWithTag("widget_help").performScrollTo().assertExists()
        assertEquals(listOf("NEXT", "lock true"), did)
        assertEquals(1, rule.onAllNodesWithTag("added_PRAYERS").fetchSemanticsNodes().size)
        assertEquals(0, rule.onAllNodesWithTag("add_PRAYERS").fetchSemanticsNodes().size)
    }

    private companion object {
        val PICTURES = setOf(WidgetSize(348f, 216f), WidgetSize(348f, 160f), WidgetSize(348f, 117f), WidgetSize(348f, 86f), WidgetSize(180f, 86f), WidgetSize(110f, 56f))
    }
}
