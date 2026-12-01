package com.quran.recitation.events

import com.quran.data.model.SuraAyah

/**
 * Recites a single ayah to the reader in the selected qari's voice. Used to offer a missed ayah
 * back when the reader gives up re-reading it and carries on (see [PhonemeFollower.Event.MovedOn]).
 */
interface AyahReciter {
  /** Recites [ayah], suspending until it finishes; returns false if it could not be played. */
  suspend fun recite(ayah: SuraAyah): Boolean
}
