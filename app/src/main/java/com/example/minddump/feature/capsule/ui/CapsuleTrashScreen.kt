package com.example.minddump.feature.capsule.ui

import android.content.res.Configuration
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.minddump.R
import com.example.minddump.core.ui.findActivityOrNull
import com.example.minddump.feature.capsule.ui.theme.CapsuleUiColorTokens
import com.example.minddump.feature.capsule.ui.theme.HomeStyleAlpha
import com.example.minddump.feature.capsule.ui.theme.HomeStyleTopBarContainerArgb
import com.example.minddump.feature.flashnote.domain.FlashNoteItem
import com.example.minddump.feature.flashnote.ui.SwipeableTrashNoteRow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsuleTrashScreen(
    items: List<FlashNoteItem>,
    onBack: () -> Unit,
    onRestore: (Long) -> Unit,
    onPermanentDelete: (Long) -> Unit,
    onPurgeExpired: () -> Unit,
) {
    val context = LocalContext.current
    DisposableEffect(context) {
        val activity = context.findActivityOrNull()
        val window = activity?.window
        if (window != null) {
            window.statusBarColor = HomeStyleTopBarContainerArgb
            WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = false
        }
        onDispose {
            if (window != null) {
                val nightMode =
                    (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                        Configuration.UI_MODE_NIGHT_YES
                window.statusBarColor = AndroidColor.TRANSPARENT
                WindowCompat.getInsetsController(window, window.decorView)?.isAppearanceLightStatusBars = !nightMode
            }
        }
    }

    Scaffold(
        containerColor = CapsuleUiColorTokens.backgroundCanvas(),
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CapsuleUiColorTokens.topBarBackground()),
            ) {
                Spacer(Modifier.windowInsetsTopHeight(WindowInsets.statusBars))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CapsuleUiColorTokens.topBarHairline()),
                )
                TopAppBar(
                    title = { Text(stringResource(R.string.capsule_trash_title)) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color.Transparent,
                        scrolledContainerColor = Color.Transparent,
                        titleContentColor = CapsuleUiColorTokens.topBarForeground(),
                        actionIconContentColor = CapsuleUiColorTokens.topBarForeground(),
                        navigationIconContentColor = CapsuleUiColorTokens.topBarForeground(),
                    ),
                    windowInsets = WindowInsets(),
                    navigationIcon = {
                        val backCd = stringResource(R.string.capsule_list_back_cd)
                        IconButton(
                            onClick = onBack,
                            colors = IconButtonDefaults.iconButtonColors(
                                contentColor = CapsuleUiColorTokens.topBarForeground(),
                                disabledContentColor = CapsuleUiColorTokens.topBarForeground()
                                    .copy(alpha = HomeStyleAlpha.disabledOnStrongContent),
                            ),
                            modifier = Modifier.semantics { contentDescription = backCd },
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                            )
                        }
                    },
                    actions = {
                        val purgeLabel = stringResource(R.string.capsule_trash_purge)
                        TextButton(
                            onClick = onPurgeExpired,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = CapsuleUiColorTokens.topBarForeground(),
                            ),
                            modifier = Modifier
                                .padding(end = 4.dp)
                                .semantics { contentDescription = purgeLabel },
                        ) {
                            Text(text = purgeLabel)
                        }
                    },
                )
            }
        },
    ) { padding ->
        if (items.isEmpty()) {
            Text(
                text = stringResource(R.string.capsule_trash_empty),
                style = MaterialTheme.typography.bodyLarge,
                color = CapsuleUiColorTokens.textPlaceholderMuted(),
                modifier = Modifier
                    .padding(padding)
                    .padding(horizontal = 12.dp, vertical = 14.dp),
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(items, key = { it.id }) { item ->
                    SwipeableTrashNoteRow(
                        item = item,
                        onPermanentDelete = { onPermanentDelete(item.id) },
                        onRestore = { onRestore(item.id) },
                    )
                }
            }
        }
    }
}
