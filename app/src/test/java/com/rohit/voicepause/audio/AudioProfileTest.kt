package com.rohit.voicepause.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioProfileTest {

    @Test
    fun aggressivenessIncreasesFromQuietToOutdoors() {
        assertTrue(AudioProfile.QUIET.vadAggressiveness < AudioProfile.BUSY.vadAggressiveness)
        assertTrue(AudioProfile.BUSY.vadAggressiveness < AudioProfile.TRAFFIC.vadAggressiveness)
    }

    @Test
    fun fromStorageResolvesIdsLegacyNamesAndFallsBackToBusy() {
        assertEquals(AudioProfile.QUIET, AudioProfile.fromStorage("quiet"))
        assertEquals(AudioProfile.TRAFFIC, AudioProfile.fromStorage("TRAFFIC"))
        assertEquals(AudioProfile.CUSTOM, AudioProfile.fromStorage("custom"))
        assertEquals(AudioProfile.BUSY, AudioProfile.fromStorage(null))
        assertEquals(AudioProfile.BUSY, AudioProfile.fromStorage("   "))
        assertEquals(AudioProfile.BUSY, AudioProfile.fromStorage("unknown_profile"))
    }

    @Test
    fun resolveHelpersNeverExposeCustomSentinels() {
        assertEquals(650, AudioProfile.CUSTOM.resolveMinVoiceEnergy(650))
        assertEquals(320L, AudioProfile.CUSTOM.resolveMinSpeechMs(320L))
        assertEquals(3, AudioProfile.CUSTOM.resolveVadAggressiveness(3))
        assertEquals(4_000L, AudioProfile.CUSTOM.resolvePauseHoldMs(4_000L))

        assertEquals(AudioProfile.BUSY.minVoiceEnergy, AudioProfile.BUSY.resolveMinVoiceEnergy(999))
        assertEquals(AudioProfile.BUSY.minSpeechMs, AudioProfile.BUSY.resolveMinSpeechMs(999L))
        assertEquals(AudioProfile.BUSY.vadAggressiveness, AudioProfile.BUSY.resolveVadAggressiveness(0))
        assertEquals(AudioProfile.BUSY.pauseHoldMs, AudioProfile.BUSY.resolvePauseHoldMs(999L))
    }
}
