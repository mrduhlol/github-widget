package com.example.githubwidget.ui.components

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.githubwidget.ContributionWidgetProvider
import com.example.githubwidget.R
import com.example.githubwidget.ui.theme.AppTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

object WidgetPinning {
    private val placementRevision = MutableStateFlow(0)
    internal val placementChanges = placementRevision.asStateFlow()

    internal fun notifyPlacementChanged() {
        placementRevision.update { it + 1 }
    }

    /** True when the launcher can add the widget for us with one tap. */
    fun isSupported(context: Context): Boolean =
        AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /**
     * Asks the launcher to place the widget. The launcher shows its own
     * confirmation. Returns false when unsupported or the request fails — show [AddWidgetHelpSheet].
     * A true result means the request was accepted, not that the user placed a widget.
     */
    fun request(context: Context, layout: com.example.githubwidget.design.WidgetLayout = com.example.githubwidget.data.Repository.design.value.layout, portrait: Boolean = false): Boolean {
        val mgr = AppWidgetManager.getInstance(context)
        if (!mgr.isRequestPinAppWidgetSupported) return false
        return runCatching {
            val provider = com.example.githubwidget.widget.WidgetKind.forLayout(layout, portrait).component(context)
            // Extras don't distinguish PendingIntents. Give each request its own identity so
            // completing one pin doesn't consume another request's one-shot callback.
            // Mutable only so the launcher can fill in EXTRA_APPWIDGET_ID on success.
            val onPinned = PendingIntent.getBroadcast(
                context, 0,
                Intent(ContributionWidgetProvider.ACTION_PINNED)
                    .setComponent(provider)
                    .putExtra("gh_widget_pin_layout", layout.name)
                    .setData(Uri.parse("gh-widgets://pin/${UUID.randomUUID()}")),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT,
            )
            mgr.requestPinAppWidget(provider, null, onPinned)
        }.getOrDefault(false)
    }
}

/** Step-by-step instructions for launchers that can't add widgets automatically. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddWidgetHelpSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = AppTheme.colors.card,
    ) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
        ) {
            Text(stringResource(R.string.add_widget_title), style = MaterialTheme.typography.headlineSmall, color = AppTheme.colors.textPrimary)
            Spacer(Modifier.height(20.dp))
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Step(1, stringResource(R.string.add_widget_step1_title), stringResource(R.string.add_widget_step1_body))
                Step(2, stringResource(R.string.add_widget_step2_title), stringResource(R.string.add_widget_step2_body))
                Step(3, stringResource(R.string.add_widget_step3_title), stringResource(R.string.add_widget_step3_body))
                Step(4, stringResource(R.string.add_widget_step4_title), stringResource(R.string.add_widget_step4_body))
            }
            Spacer(Modifier.height(24.dp))
            PrimaryButton(stringResource(R.string.action_got_it), onDismiss)
        }
    }
}

@Composable
private fun Step(n: Int, title: String, body: String) {
    Row(verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text("$n", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = AppTheme.colors.textPrimary)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = AppTheme.colors.textSecondary)
        }
    }
}
