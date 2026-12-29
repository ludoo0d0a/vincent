package fr.geoking.vincent.ai

import androidx.compose.runtime.Composable

/**
 * Returns a callback that captures a label photo and yields its JPEG bytes.
 *
 * Android uses the system camera (full-resolution) via `TakePicture` + a
 * FileProvider. Guided multi-frame scan uses CameraX separately ([LabelLiveScanScreen]);
 * this remains the one-shot / fallback capture path.
 */
@Composable
expect fun rememberPhotoCapture(onJpeg: (ByteArray) -> Unit): () -> Unit
