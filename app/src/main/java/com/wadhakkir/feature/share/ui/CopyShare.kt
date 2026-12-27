package com.wadhakkir.feature.share.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** The phone's clipboard and its own share list. Offline, and without any permission. */
object TextSharing {
    const val COPY = "نسخ"
    const val SHARE = "مشاركة"

    fun copy(context: Context, text: String) {
        val clipboard = context.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("وَذَكِّر", text))
        // From Android 13 the phone itself says that something was copied.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) Toast.makeText(context, "تم النسخ", Toast.LENGTH_SHORT).show()
    }

    /** The user chooses the app; this one never knows which. */
    fun chooser(text: String): Intent =
        Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), SHARE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

/** «نسخ» and «مشاركة» for one text. [text] is built only on a tap; [about] tells a screen reader what they act on. */
@Composable
fun CopyShareRow(about: String, modifier: Modifier = Modifier, text: () -> String) {
    val context = LocalContext.current
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        SmallAction(Icons.Outlined.ContentCopy, TextSharing.COPY, about, "copy_text") { TextSharing.copy(context, text()) }
        SmallAction(Icons.Outlined.Share, TextSharing.SHARE, about, "share_text") { context.startActivity(TextSharing.chooser(text())) }
    }
}

/** A text button keeps the 48 dp touch area whatever its size on the screen. */
@Composable
private fun SmallAction(icon: ImageVector, label: String, about: String, tag: String, onClick: () -> Unit) {
    TextButton(
        onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp),
        modifier = Modifier.testTag(tag).semantics { contentDescription = "$label: $about" },
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
