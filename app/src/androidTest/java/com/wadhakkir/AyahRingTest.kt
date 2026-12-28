package com.wadhakkir

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Rect
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.wadhakkir.core.designsystem.component.WaAyah
import com.wadhakkir.core.designsystem.theme.WaQuranReadingStyle
import com.wadhakkir.core.time.WaDates
import java.io.File
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The number of an ayah is one ring with its digits in their order, on every Android version. The font draws the ring; some
 * versions turn the digits round, and 103 then showed as two rings. The right picture is drawn here with a fixed direction.
 */
@RunWith(AndroidJUnit4::class)
class AyahRingTest {
    @get:Rule
    val rule = createComposeRule()

    private val numbers = listOf(3, 18, 103, 109, 110, 112, 113, 286)

    @Test
    fun everyNumberIsOneRingWithItsDigitsInOrder() {
        rule.setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl, LocalDensity provides Density(2f)) {
                Column(Modifier.background(Color.White).fillMaxWidth()) {
                    numbers.forEach { n ->
                        WaAyah("", n, Modifier.testTag("ring_$n").fillMaxWidth().background(Color.White).padding(horizontal = 12.dp), style = WaQuranReadingStyle.copy(fontSize = 30.sp), color = Color.Black)
                    }
                }
            }
        }
        val font = ResourcesCompat.getFont(ApplicationProvider.getApplicationContext<Context>(), R.font.hafs_20)!!
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = font; textSize = 60f; color = AndroidColor.BLACK }
        val problems = mutableListOf<String>()
        numbers.forEach { n ->
            val shown = rule.onNodeWithTag("ring_$n").captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
            save(shown, "ring_$n")
            val screen = ink(shown)
            val right = ink(drawn(WaDates.digits("$n"), paint))
            val turned = ink(drawn(WaDates.digits("$n").reversed(), paint))
            val difference = distance(screen, right)
            if (abs(screen.width - right.width) > 3) problems += "$n: ${screen.width} px wide, one ring is ${right.width}"
            if (difference > 0.12f) problems += "$n: differs from its ring by $difference"
            if (n >= 10 && "$n" != "$n".reversed() && distance(screen, turned) <= difference) problems += "$n: its digits are turned round"
        }
        assertTrue("Android ${Build.VERSION.RELEASE}: $problems", problems.isEmpty())
    }

    private fun drawn(digits: String, paint: Paint): Bitmap = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888).also {
        it.eraseColor(AndroidColor.WHITE)
        Canvas(it).drawTextRun(digits, 0, digits.length, 0, digits.length, 100f, 120f, true, paint)
    }

    private fun isInk(pixel: Int) = AndroidColor.green(pixel) < 235

    /** Only what is drawn, without the white around it. */
    private fun ink(b: Bitmap): Bitmap {
        val box = Rect(b.width, b.height, 0, 0)
        for (y in 0 until b.height) for (x in 0 until b.width) if (isInk(b.getPixel(x, y))) box.union(x, y, x + 1, y + 1)
        assertTrue("nothing is drawn", box.width() > 0 && box.height() > 0)
        return Bitmap.createBitmap(b, box.left, box.top, box.width(), box.height())
    }

    /** The part of the picture that differs, on a coarse grid: the edges of the letters are smoothed in two ways. */
    private fun distance(a: Bitmap, b: Bitmap): Float {
        val side = 24
        fun grid(p: Bitmap) = FloatArray(side * side) { i ->
            val x0 = i % side * p.width / side; val x1 = ((i % side + 1) * p.width / side).coerceAtLeast(x0 + 1)
            val y0 = i / side * p.height / side; val y1 = ((i / side + 1) * p.height / side).coerceAtLeast(y0 + 1)
            var dark = 0
            for (y in y0 until y1) for (x in x0 until x1) if (isInk(p.getPixel(x.coerceAtMost(p.width - 1), y.coerceAtMost(p.height - 1)))) dark++
            dark.toFloat() / ((x1 - x0) * (y1 - y0))
        }
        val first = grid(a); val second = grid(b)
        return first.indices.sumOf { abs(first[it] - second[it]).toDouble() }.toFloat() / first.size
    }

    private fun save(picture: Bitmap, name: String) {
        val folder = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir") ?: return
        runCatching { File(folder).mkdirs(); File(folder, "${name}_android${Build.VERSION.RELEASE}.png").outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }
}
