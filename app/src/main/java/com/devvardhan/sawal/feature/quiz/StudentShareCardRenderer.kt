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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.designsystem.PrimaryButton
import com.devvardhan.sawal.core.designsystem.SawalCard
import com.devvardhan.sawal.core.designsystem.SawalDialog
import com.devvardhan.sawal.core.designsystem.SawalSpacing
import com.devvardhan.sawal.core.designsystem.SawalSwitchRow
import com.devvardhan.sawal.core.designsystem.TertiaryButton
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

        val neoInk = Color.rgb(10, 10, 12)
        val neoBg = Color.rgb(249, 251, 252)
        val neoLime = Color.rgb(163, 230, 53)
        val neoPurple = Color.rgb(138, 63, 252)

        // Neo-brutalist off-white background
        canvas.drawColor(neoBg)

        // Hard shadow behind card
        val cardRect = RectF(64f, 96f, CARD_WIDTH_PX - 64f, CARD_HEIGHT_PX - 96f)
        val shadowRect = RectF(cardRect).apply { offset(14f, 14f) }
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoInk
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(shadowRect, 40f, 40f, shadowPaint)

        // Bordered white inner card
        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoInk
            style = Paint.Style.STROKE
            strokeWidth = 8f
        }
        canvas.drawRoundRect(cardRect, 40f, 40f, cardPaint)
        canvas.drawRoundRect(cardRect, 40f, 40f, borderPaint)

        // Sawal. wordmark
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoInk
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val brandText = model.appTitle
        canvas.drawText(brandText, 128f, 198f, brandPaint)
        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoLime
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(".", 128f + brandPaint.measureText(brandText), 198f, dotPaint)

        // Subject label
        val subjectPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(66, 71, 82)
            textSize = 36f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        drawWrappedText(
            canvas = canvas,
            text = model.subjectName.ifBlank { model.appTitle },
            paint = subjectPaint,
            x = 128f,
            y = 248f,
            maxWidth = CARD_WIDTH_PX - 256,
        )

        // Quiz title
        val quizTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoInk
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

        // Neo lime score highlight block with hard shadow + border
        val scorePanelRect = RectF(128f, 540f, CARD_WIDTH_PX - 128f, 890f)
        val scoreShadow = RectF(scorePanelRect).apply { offset(10f, 10f) }
        canvas.drawRoundRect(scoreShadow, 32f, 32f, shadowPaint)
        val scorePanelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoLime
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(scorePanelRect, 32f, 32f, scorePanelPaint)
        canvas.drawRoundRect(scorePanelRect, 32f, 32f, borderPaint)

        val scoreTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = neoInk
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
            color = neoInk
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

        // Rank badge (purple pill with border & shadow)
        if (!model.rankLabel.isNullOrBlank()) {
            val rankRect = RectF(260f, 940f, CARD_WIDTH_PX - 260f, 1044f)
            val rankShadow = RectF(rankRect).apply { offset(8f, 8f) }
            canvas.drawRoundRect(rankShadow, 52f, 52f, shadowPaint)
            val rankBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = neoPurple
                style = Paint.Style.FILL
            }
            canvas.drawRoundRect(rankRect, 52f, 52f, rankBgPaint)
            canvas.drawRoundRect(rankRect, 52f, 52f, borderPaint)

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
    SawalDialog(
        title = stringResource(R.string.share_card_dialog_title),
        onDismiss = onDismiss,
        confirmButton = {
            PrimaryButton(
                text = stringResource(
                    if (isGenerating) R.string.share_card_generating else R.string.share_card_share_button,
                ),
                onClick = onConfirmShare,
                enabled = !isGenerating,
                modifier = Modifier,
            )
        },
        dismissButton = {
            TertiaryButton(
                text = stringResource(R.string.action_cancel),
                onClick = onDismiss,
                enabled = !isGenerating,
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SawalSpacing.md)) {
            SawalCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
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
            SawalSwitchRow(
                title = stringResource(R.string.share_card_show_name_toggle),
                checked = showMyName,
                onCheckedChange = onToggleShowMyName,
                enabled = !isGenerating,
            )
        }
    }
}
