package app.pagewise.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.pagewise.MainActivity
import app.pagewise.core.database.PagewiseDataRepository
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.firstOrNull

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun dataRepository(): PagewiseDataRepository
}

/**
 * Calm home-screen widget displaying the reader's most recent book and progress.
 * Reads from the singleton [PagewiseDataRepository] via a Hilt [EntryPoint].
 */
class CurrentBookWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val repository = EntryPointAccessors.fromApplication(
            context.applicationContext,
            WidgetEntryPoint::class.java,
        ).dataRepository()

        val lastBook = repository.observeLastReadBook().firstOrNull()
            ?: repository.observeBooks().firstOrNull()?.firstOrNull()

        provideContent {
            GlanceTheme {
                WidgetContent(
                    title = lastBook?.title ?: "Pagewise",
                    subtitle = lastBook?.let { "${it.displayAuthor} · ${it.progressPercent}%" }
                        ?: "Tap to open your library",
                    progress = lastBook?.totalProgression?.toFloat() ?: 0f,
                )
            }
        }
    }

    @Composable
    private fun WidgetContent(title: String, subtitle: String, progress: Float) {
        Column(
            modifier = GlanceModifier
                .fillMaxSize()
                .background(GlanceTheme.colors.surface)
                .cornerRadius(12.dp)
                .clickable(actionStartActivity<MainActivity>())
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "CURRENTLY READING",
                style = TextStyle(
                    fontSize = 10.sp,
                    color = GlanceTheme.colors.primary,
                    fontWeight = FontWeight.Medium,
                ),
            )
            Spacer(GlanceModifier.height(2.dp))
            Text(
                text = title,
                maxLines = 1,
                style = TextStyle(
                    fontSize = 15.sp,
                    color = GlanceTheme.colors.onSurface,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Text(
                text = subtitle,
                maxLines = 1,
                style = TextStyle(
                    fontSize = 12.sp,
                    color = GlanceTheme.colors.onSurfaceVariant,
                ),
            )
            if (progress > 0f) {
                Spacer(GlanceModifier.height(8.dp))
                LinearProgressIndicator(
                    progress = progress.coerceIn(0f, 1f),
                    modifier = GlanceModifier.fillMaxWidth().height(4.dp),
                )
            }
        }
    }
}

class CurrentBookWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CurrentBookWidget()
}
