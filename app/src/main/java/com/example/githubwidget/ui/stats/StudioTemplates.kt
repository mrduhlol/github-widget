package com.example.githubwidget.ui.stats

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.example.githubwidget.data.UserData
import com.example.githubwidget.design.NumberFont
import com.example.githubwidget.design.WidgetDesign
import com.example.githubwidget.ui.theme.AppTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun StudioTemplates(
    data: UserData,
    avatar: Bitmap?,
    design: WidgetDesign,
    numberFont: NumberFont,
    config: ShareConfig,
    onSelect: (ShareTemplate) -> Unit,
) {
    val context = LocalContext.current
    val state = rememberLazyListState(initialFirstVisibleItemIndex = config.template.ordinal)
    LaunchedEffect(state, config.template) {
        val layout = state.layoutInfo
        val index = config.template.ordinal
        val item = layout.visibleItemsInfo.firstOrNull { it.index == index }
        if (item == null || item.offset < layout.viewportStartOffset ||
            item.offset + item.size > layout.viewportEndOffset
        ) {
            state.scrollToItem(index)
        }
    }

    LazyRow(
        modifier = Modifier.fillMaxWidth().selectableGroup(),
        state = state,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        items(ShareTemplate.entries, key = { it.name }) { template ->
            val selected = template == config.template
            val poster = config.copy(
                template = template,
                format = ShareFormat.POST,
                exportType = ExportType.PNG,
                twinkleSpeed = TwinkleSpeed.OFF,
                dotAnimation = DotAnimation.TWINKLE,
            )
            val thumbnail by produceState<ImageBitmap?>(null, context, data, avatar, design, numberFont, poster) {
                value = withContext(Dispatchers.Default) {
                    val bitmap = Bitmap.createBitmap(240, 300, Bitmap.Config.ARGB_8888)
                    ShareImage.drawFrame(
                        Canvas(bitmap), context, data, avatar, design, numberFont, poster,
                        progress = 1f,
                        targetWidth = bitmap.width.toFloat(),
                        targetHeight = bitmap.height.toFloat(),
                    )
                    bitmap.asImageBitmap()
                }
            }

            val colors = AppTheme.colors
            val frame = MaterialTheme.shapes.small
            val corners = MaterialTheme.shapes.extraSmall
            Column(
                modifier = Modifier
                    .clip(frame)
                    .selectable(selected, role = Role.RadioButton, onClick = { onSelect(template) }),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val outline = if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, frame)
                    else Modifier
                Box(
                    modifier = outline
                        .padding(4.dp)
                        .size(76.dp, 95.dp)
                        .clip(corners)
                        .background(colors.raised)
                        .border(1.dp, colors.hairline, corners),
                ) {
                    thumbnail?.let {
                        Image(bitmap = it, contentDescription = null, modifier = Modifier.matchParentSize())
                    }
                }
                Text(
                    text = template.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (selected) colors.textPrimary else colors.textSecondary,
                )
            }
        }
    }
}
