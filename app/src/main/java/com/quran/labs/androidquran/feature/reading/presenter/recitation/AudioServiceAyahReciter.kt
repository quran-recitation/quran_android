package com.quran.labs.androidquran.feature.reading.presenter.recitation

import android.content.Context
import android.content.Intent
import com.quran.data.di.AppScope
import com.quran.data.model.SuraAyah
import com.quran.labs.androidquran.common.audio.model.QariItem
import com.quran.labs.androidquran.common.audio.model.playback.AudioPathInfo
import com.quran.labs.androidquran.common.audio.model.playback.AudioRequest
import com.quran.labs.androidquran.common.audio.model.playback.AudioStatus
import com.quran.labs.androidquran.common.audio.repository.AudioStatusRepository
import com.quran.labs.androidquran.common.audio.repository.CurrentQariManager
import com.quran.labs.androidquran.common.audio.util.AudioExtensionDecider
import com.quran.labs.androidquran.service.AudioService
import com.quran.labs.androidquran.util.AudioUtilsInterface
import com.quran.mobile.di.qualifier.ApplicationContext
import com.quran.recitation.events.AyahReciter
import dev.zacsweers.metro.ContributesBinding
import dev.zacsweers.metro.Inject
import dev.zacsweers.metro.SingleIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/**
 * Recites a single ayah through the app's audio service, in the selected qari's voice, suspending
 * until it finishes. Used to offer a missed ayah back to the reader (see [AyahReciter]). Only ayahs
 * whose audio is already downloaded are recited; otherwise the reader is left to carry on.
 */
@SingleIn(AppScope::class)
@ContributesBinding(AppScope::class)
@Inject
class AudioServiceAyahReciter(
  @ApplicationContext private val context: Context,
  private val qariManager: CurrentQariManager,
  private val audioUtils: AudioUtilsInterface,
  private val audioExtensionDecider: AudioExtensionDecider,
  private val audioStatusRepository: AudioStatusRepository,
) : AyahReciter {

  override suspend fun recite(ayah: SuraAyah): Boolean {
    val qari = QariItem.fromQari(context, qariManager.currentQari())
    val localPath = audioUtils.getLocalQariUrl(qari) ?: return false
    val databasePath = audioUtils.getQariDatabasePathIfGapless(qari)
    val extension = audioExtensionDecider.audioExtensionForQari(qari)
    val allowed = audioExtensionDecider.allowedAudioExtensions(qari)
    // Gapped qaris store a file per ayah (sura/ayah.ext); gapless ones, a file per sura (sura.ext).
    val urlFormat = if (databasePath.isNullOrEmpty()) {
      localPath + File.separator + "%d" + File.separator + "%d." + extension
    } else {
      localPath + File.separator + "%03d." + extension
    }
    if (!audioUtils.haveAllFiles(urlFormat, localPath, ayah, ayah, qari.isGapless, allowed)) return false

    val request = AudioRequest(
      start = ayah,
      end = ayah,
      qari = qari,
      repeatInfo = 0,
      rangeRepeatInfo = 0,
      enforceBounds = true,
      playbackSpeed = 1f,
      shouldStream = false,
      audioPathInfo = AudioPathInfo(urlFormat, localPath, databasePath, allowed),
    )
    val intent = Intent(context, AudioService::class.java)
      .setAction(AudioService.ACTION_PLAYBACK)
      .putExtra(AudioService.EXTRA_PLAY_INFO, request)
    context.startService(intent)

    // Wait for playback to start and then finish; cap the wait so a failure cannot hang listening.
    withTimeoutOrNull(MAX_RECITE_MS) {
      audioStatusRepository.audioPlaybackFlow.first { it is AudioStatus.Playback }
      audioStatusRepository.audioPlaybackFlow.first { it is AudioStatus.Stopped }
    }
    return true
  }

  private companion object {
    const val MAX_RECITE_MS = 60_000L
  }
}
