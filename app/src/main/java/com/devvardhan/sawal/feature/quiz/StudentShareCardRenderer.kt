package com.devvardhan.sawal.feature.quiz

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.ExportFileStore
import com.devvardhan.sawal.domain.model.ShareCardModel
import java.io.FileOutputStream

/**
 * Renders a 1080x1350 PNG student result share card with Android Canvas and exports it
 * through FileProvider cache storage. Never draws questions or answer data.
 */
object StudentShareCardRenderer {
    const val CARD_WIDTH_PX = 1080
    const val CARD_HEIGHT_PX = 1350

    fun renderToCacheUri(
        context: Context,
        model: ShareCardModel,
    ): Uri {
        val bitmap = renderBitmap(model)
        try {
            val file = ExportFileStore.prepareExportFile(
                context = context,
                fileName = "sawal-result-${model.attemptId}.png",
            )
            FileOutputStream(file).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.flush()
            }
            return ExportFileStore.getShareUri(context, file)
        } finally {
            bitmap.recycle()
        }
    }

    fun renderBitmap(model: ShareCardModel): Bitmap {
        val bitmap = createBitmap(CARD_WIDTH_PX, CARD_HEIGHT_PX)
        val canvas = Canvas(bitmap)

        // Background gradient
        val bgPaint = Paint().apply {
            shader = LinearGradient(
                0f,
                0f,
                CARD_WIDTH_PX.toFloat(),
                CARD_HEIGHT_PX.toFloat(),
                intArrayOf(Color.rgb(20, 48, 92), Color.rgb(34, 86, 146), Color.rgb(18, 34, 64)),
                null,
                Shader.TileMode.CLAMP,
            )
        }
        canvas.drawRect(0f, 0f, CARD_WIDTH_PX.toFloat(), CARD_HEIGHT_PX.toFloat(), bgPaint)

        // Elevated white inner card
        val cardRect = RectF(64f, 96f, CARD_WIDTH_PX - 64f, CARD_HEIGHT_PX - 96f)
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(cardRect, 48f, 48f, cardPaint)

        // Brand pill / title
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(26, 75, 140)
            textSize = 48f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(model.appTitle, 128f, 200f, brandPaint)

        // Subject label
        val subjectPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(86, 98, 118)
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(
            canvas = canvas,
            text = model.subjectName.ifBlank { model.appTitle },
            paint = subjectPaint,
            x = 128f,
            y = 250f,
            maxWidth = CARD_WIDTH_PX - 256,
        )

        // Quiz title
        val quizTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(18, 24, 38)
            textSize = 58f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(
            canvas = canvas,
            text = model.quizTitle,
            paint = quizTitlePaint,
            x = 128f,
            y = 330f,
            maxWidth = CARD_WIDTH_PX - 256,
        )

        // Score highlight block
        val scorePanelRect = RectF(128f, 540f, CARD_WIDTH_PX - 128f, 890f)
        val scorePanelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(236, 243, 255)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(scorePanelRect, 36f, 36f, scorePanelPaint)

        val scoreTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(20, 62, 122)
            textSize = 132f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "${model.score} / ${model.total}",
            CARD_WIDTH_PX / 2f,
            715f,
            scoreTextPaint,
        )

        val pctPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(42, 86, 148)
            textSize = 56f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "${model.percentage}%",
            CARD_WIDTH_PX / 2f,
            815f,
            pctPaint,
        )

        // Rank badge (only if ranked and leaderboard not hidden)
        if (!model.rankLabel.isNullOrBlank()) {
            val rankRect = RectF(260f, 940f, CARD_WIDTH_PX - 260f, 1044f)
            val rankBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(24, 108, 66)
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rankRect, 52f, 52f, rankBgPaint)

            val rankTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 44f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                "Rank ${model.rankLabel}",
                CARD_WIDTH_PX / 2f,
                1008f,
                rankTextPaint,
            )
        }

        // Student name (only when Show my name is toggled ON)
        if (!model.displayName.isNullOrBlank()) {
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(34, 42, 56)
                textSize = 44f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(
                model.displayName,
                CARD_WIDTH_PX / 2f,
                1140f,
                namePaint,
            )
        }

        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(120, 130, 146)
            textSize = 30f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            model.appTitle,
            CARD_WIDTH_PX / 2f,
            CARD_HEIGHT_PX - 150f,
            footerPaint,
        )

        return bitmap
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Int,
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(3)
            .build()
        canvas.withTranslation(x, y) {
            layout.draw(this)
        }
    }
}

@Composable
fun ShareResultDialog(
    model: ShareCardModel,
    showMyName: Boolean,
    isGenerating: Boolean,
    onToggleShowMyName: (Boolean) -> Unit,
    onConfirmShare: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.share_card_dialog_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = model.subjectName.ifBlank { model.appTitle },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = model.quizTitle,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = "${stringResource(R.string.result_score_format, model.score, model.total)} · ${
                                stringResource(R.string.result_percentage_format, model.percentage)
                            }",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        if (!model.rankLabel.isNullOrBlank()) {
                            Text(
                                text = stringResource(R.string.share_card_rank_format, model.rankLabel),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        if (!model.displayName.isNullOrBlank()) {
                            Text(
                                text = model.displayName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.share_card_show_name_toggle),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Switch(
                        checked = showMyName,
                        onCheckedChange = onToggleShowMyName,
                        enabled = !isGenerating,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmShare,
                enabled = !isGenerating,
            ) {
                Text(
                    stringResource(
                        if (isGenerating) R.string.share_card_generating else R.string.share_card_share_button,
                    ),
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isGenerating) {
                Text(stringResource(R.string.action_cancel))
            }
        },
    )
}
