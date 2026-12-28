package com.wadhakkir.feature.quran.share

import androidx.compose.foundation.layout.height
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.Image
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaLoading
import com.wadhakkir.core.designsystem.component.WaPrimaryButton
import com.wadhakkir.core.designsystem.component.WaSecondaryButton
import com.wadhakkir.core.designsystem.component.WaSegments
import com.wadhakkir.core.designsystem.theme.QuranPalettes
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.feature.share.ui.TextSharing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** «مشاركة» for one ayah or more: a picture on paper or night, or text with its tashkeel or without. */
@Composable
fun AyahShareDialog(shared: SharedAyat, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var night by rememberSaveable { mutableStateOf(false) }
    val colors = if (night) QuranPalettes.Night else QuranPalettes.Cream
    val picture by produceState<Bitmap?>(null, shared, night) { value = withContext(Dispatchers.Default) { AyahPicture.draw(context, shared, colors) } }
    fun send(intent: Intent) { runCatching { context.startActivity(intent) } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = WaTheme.colors.card,
        title = { Text(shared.referenceAr, style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(WaTheme.spacing.cards)) {
                WaSegments(listOf("ورقي", "ليلي"), if (night) 1 else 0) { night = it == 1 }
                Box(Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 320.dp), contentAlignment = Alignment.Center) {
                    val shown = picture
                    if (shown == null) WaLoading(Modifier.fillMaxWidth().height(200.dp))
                    else Image(shown.asImageBitmap(), contentDescription = "صورة ${shared.referenceAr}", contentScale = ContentScale.Fit, modifier = Modifier.testTag("ayah_picture"))
                }
                WaPrimaryButton(
                    "شارك الصورة", modifier = Modifier.fillMaxWidth(), enabled = picture != null,
                    onClick = { picture?.let { p -> scope.launch { send(withContext(Dispatchers.IO) { AyahPicture.file(context, p) }); onDismiss() } } },
                )
                WaSecondaryButton("شارك النص بالتشكيل", modifier = Modifier.fillMaxWidth(), onClick = { send(TextSharing.chooser(shared.text(true))); onDismiss() })
                WaSecondaryButton("شارك النص بلا تشكيل", modifier = Modifier.fillMaxWidth(), onClick = { send(TextSharing.chooser(shared.text(false))); onDismiss() })
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق") } },
    )
}
