package fr.geoking.vincent.ai

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale

/** Displays an in-memory JPEG. No-op when [jpeg] is null or empty. */
@Composable
expect fun JpegImage(
    jpeg: ByteArray?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Fit,
)
