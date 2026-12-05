package com.example.minddump.feature.flashnote.ui

import android.graphics.Color as AndroidColor
import android.text.method.LinkMovementMethod
import android.util.TypedValue
import android.widget.TextView
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.widget.TextViewCompat
import com.example.minddump.di.RepositoryModule
import com.example.minddump.feature.capsule.ui.theme.CapsuleEditorSurfaceKind
import com.example.minddump.feature.capsule.ui.theme.capsuleEditorSurfaceVisual

@Composable
fun MarkdownReadOnlyPreview(
    markdown: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    notepadLineSpacing: Dp? = null,
    onLongPress: (() -> Unit)? = null,
    textColor: Color = capsuleEditorSurfaceVisual(CapsuleEditorSurfaceKind.MarkdownPreview).primaryInk,
    placeholderColor: Color = capsuleEditorSurfaceVisual(CapsuleEditorSurfaceKind.MarkdownPreview).secondaryInk,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val markwonFactory = remember {
        RepositoryModule.provideMarkwonFactory(context.applicationContext)
    }
    val previewMarkwon = remember(markwonFactory) { markwonFactory.createPreviewMarkwon() }
    val lineSpacingPx = notepadLineSpacing?.let { with(density) { it.roundToPx() } }
    val bodySp = MaterialTheme.typography.bodyLarge.fontSize.let { u ->
        if (u.type == TextUnitType.Sp) u.value else 16f
    }
    val inkArgb = textColor.toArgb()
    val hintArgb = placeholderColor.toArgb()
    AndroidView(
        modifier = modifier
            .fillMaxWidth(),
        factory = { ctx ->
            TextView(ctx).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { tv ->
            tv.isLongClickable = onLongPress != null
            tv.setOnLongClickListener(
                if (onLongPress != null) {
                    android.view.View.OnLongClickListener {
                        onLongPress()
                        true
                    }
                } else {
                    null
                },
            )
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, bodySp)
            if (lineSpacingPx != null) {
                TextViewCompat.setLineHeight(tv, lineSpacingPx)
                tv.setLineSpacing(0f, 1f)
            } else {
                tv.setLineSpacing(0f, 1.22f)
            }
            tv.setPadding(0, 0, 0, 0)
            if (markdown.isBlank()) {
                tv.text = placeholder
                tv.setTextColor(hintArgb)
            } else {
                previewMarkwon.setMarkdown(tv, markdown)
                tv.setTextColor(inkArgb)
            }
        },
    )
}
