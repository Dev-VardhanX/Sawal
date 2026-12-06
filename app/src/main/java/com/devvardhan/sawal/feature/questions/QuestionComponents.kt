package com.devvardhan.sawal.feature.questions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.devvardhan.sawal.BuildConfig
import com.devvardhan.sawal.R
import com.devvardhan.sawal.core.util.StorageUrlBuilder

/**
 * Displays a question or option image either from a picked local URI or from the
 * stored relative Supabase Storage path resolved against [BuildConfig.SUPABASE_URL].
 */
@Composable
fun QuestionImageView(
    image: ImageSelection,
    contentDescription: String,
    modifier: Modifier = Modifier,
    maxHeight: Dp = 180.dp,
) {
    val model: String? = when (image) {
        is ImageSelection.None -> null
        is ImageSelection.Local -> image.uriString
        is ImageSelection.Remote -> StorageUrlBuilder.questionImageUrl(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            objectPath = image.path,
        )
    }

    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier
                .fillMaxWidth()
                .heightIn(max = maxHeight)
                .clip(RoundedCornerShape(8.dp)),
        )
    }
}

/**
 * Live read-only preview of how a student sees the question during a quiz
 * (does not highlight the correct option or reveal the explanation).
 */
@Composable
fun QuestionStudentPreviewCard(
    body: String,
    questionImage: ImageSelection,
    options: List<OptionDraft>,
    timeLimitSec: Int?,
    modifier: Modifier = Modifier,
) {
    val cleanBody = body.trim()
    val hasContent = cleanBody.isNotEmpty() || questionImage !is ImageSelection.None

    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.section_student_preview),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (timeLimitSec != null) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.question_time_limit_badge_format, timeLimitSec),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (!hasContent) {
                Text(
                    text = stringResource(R.string.preview_placeholder_question),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                if (questionImage !is ImageSelection.None) {
                    QuestionImageView(
                        image = questionImage,
                        contentDescription = stringResource(R.string.cd_question_image_preview),
                        maxHeight = 160.dp,
                    )
                    if (cleanBody.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
                if (cleanBody.isNotEmpty()) {
                    Text(
                        text = cleanBody,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { index, option ->
                    val letter = ('A' + index).toString()
                    val optText = option.body.trim()
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    modifier = Modifier.size(24.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = letter,
                                            style = MaterialTheme.typography.labelMedium,
                                        )
                                    }
                                }
                                Text(
                                    text = optText.ifEmpty {
                                        stringResource(R.string.preview_placeholder_option, letter)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (optText.isEmpty()) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                            if (option.image !is ImageSelection.None) {
                                Spacer(modifier = Modifier.height(6.dp))
                                QuestionImageView(
                                    image = option.image,
                                    contentDescription = stringResource(
                                        R.string.cd_option_image_preview,
                                        index + 1,
                                    ),
                                    maxHeight = 110.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
