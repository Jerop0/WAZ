@file:OptIn(ExperimentalLayoutApi::class)

package com.wadhakkir.feature.share.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.wadhakkir.core.designsystem.component.WaIcons
import com.wadhakkir.core.designsystem.component.WaTextAction
import com.wadhakkir.core.designsystem.theme.WaTheme
import com.wadhakkir.core.notifications.keepRunning

/** The phone's clipboard and its own share list. Offline, and without any permission. */
object TextSharing {
    const val COPY = "نسخ"
    const val SHARE = "مشاركة"

    fun copy(context: Context, text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("WaZaker", text))
        // From Android 13 the phone itself says that something was copied.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
    }

    /** The user chooses the app; this one never knows which. */
    fun chooser(text: String): Intent =
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), SHARE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** A text that is too long for the phone's share list, or a phone without one, does not close the app. */
    fun share(context: Context, text: String) {
        keepRunning("WaShare", "the share list") { context.startActivity(chooser(text)) }
    }
}

/**
 * The line of actions under a text: «نسخ», «مشاركة», and at its end the bookmark when [onSave] is given. [text] is built only
 * on a tap; [about] tells a screen reader what they act on.
 */
@Composable
fun CopyShareRow(about: String, modifier: Modifier = Modifier, saved: Boolean = false, onSave: (() -> Unit)? = null, first: @Composable () -> Unit = {}, text: () -> String) {
    val context = LocalContext.current
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        // On a narrow phone with large letters the words go to a second line; the bookmark keeps its place.
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            first()
            SmallAction(WaIcons.Copy, TextSharing.COPY, about, "copy_text") { TextSharing.copy(context, text()) }
            SmallAction(WaIcons.Share, TextSharing.SHARE, about, "share_text") { TextSharing.share(context, text()) }
        }
        if (onSave != null) SaveMark(about, saved, onSave)
    }
}

/** «نسخ» and «مشاركة» as two signs without words, beside the title of a card that shows only a title. 48 dp each. */
@Composable
fun CopyShareIcons(about: String, saved: Boolean = false, onSave: (() -> Unit)? = null, text: () -> String) {
    val context = LocalContext.current
    Row {
        IconButton(onClick = { TextSharing.copy(context, text()) }, modifier = Modifier.size(48.dp).testTag("copy_text")) {
            Icon(WaIcons.Copy, contentDescription = "${TextSharing.COPY}: $about", tint = WaTheme.colors.accent, modifier = Modifier.size(22.dp))
        }
        IconButton(onClick = { TextSharing.share(context, text()) }, modifier = Modifier.size(48.dp).testTag("share_text")) {
            Icon(WaIcons.Share, contentDescription = "${TextSharing.SHARE}: $about", tint = WaTheme.colors.accent, modifier = Modifier.size(22.dp))
        }
        if (onSave != null) SaveMark(about, saved, onSave)
    }
}

/** The bookmark of a post, an ayah or a hadith. */
@Composable
fun SaveMark(about: String, saved: Boolean, onSave: () -> Unit, modifier: Modifier = Modifier) {
    IconToggleButton(checked = saved, onCheckedChange = { onSave() }, modifier = modifier.offset(x = 12.dp).testTag("save_mark")) {
        Icon(
            if (saved) WaIcons.BookmarkFilled else WaIcons.Bookmark, contentDescription = (if (saved) "إزالة من المحفوظات" else "حفظ") + ": $about",
            tint = if (saved) WaTheme.colors.accent else WaTheme.colors.textSecondary, modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
fun SmallAction(icon: ImageVector, label: String, about: String, tag: String, onClick: () -> Unit) =
    WaTextAction(label, onClick, Modifier.testTag(tag).semantics { contentDescription = "$label: $about" }, icon)
