package ir.chameh.app.components

import androidx.annotation.StringRes
import ir.chameh.app.R
import ir.chameh.app.domain.model.DownloadStatus
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@StringRes
fun downloadStatusLabelRes(status: DownloadStatus): Int =
  when (status) {
    DownloadStatus.QUEUED -> R.string.download_status_queued
    DownloadStatus.DOWNLOADING -> R.string.download_status_downloading
    DownloadStatus.VERIFYING -> R.string.download_status_verifying
    DownloadStatus.IMPORTING -> R.string.download_status_importing
    DownloadStatus.COMPLETED -> R.string.download_status_completed
    DownloadStatus.FAILED -> R.string.download_status_failed
    DownloadStatus.CANCELLED -> R.string.download_status_cancelled
    DownloadStatus.RETRYING -> R.string.download_status_retrying
  }

fun formatByteSizeLabel(bytes: Long): Pair<Int, String>? {
  if (bytes <= 0L) return null
  return if (bytes >= 1_048_576L) {
    val mb = String.format(Locale.US, "%.1f", bytes / 1_048_576.0).toPersianDigits()
    R.string.download_size_mb to mb
  } else {
    val kb = maxOf(1L, (bytes + 1023L) / 1024L).toInt().toPersianDigits()
    R.string.download_size_kb to kb
  }
}

fun formatDownloadTimestamp(epochMillis: Long): String? {
  if (epochMillis <= 0L) return null
  val formatter = SimpleDateFormat("yyyy/MM/dd", Locale.US)
  return formatter.format(Date(epochMillis)).toPersianDigits()
}
