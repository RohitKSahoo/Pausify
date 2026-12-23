package com.rohit.voicepause.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class SpeakerVerificationTest {

    private fun cosineSimilarity(vec1: FloatArray, vec2: FloatArray): Float {
        if (vec1.size != vec2.size || vec1.isEmpty()) return 0f
        var dot = 0f
        for (i in vec1.indices) {
            dot += vec1[i] * vec2[i]
        }
        return dot
    }

    private fun normalize(vec: FloatArray): FloatArray {
        var sumSq = 0.0
        for (v in vec) sumSq += v * v
        val norm = sqrt(sumSq).toFloat()
        if (norm <= 1e-6f) return vec
        return FloatArray(vec.size) { vec[it] / norm }
    }

    @Test
    fun testIdenticalVectorsHaveCosineSimilarityOne() {
        val raw = FloatArray(192) { (it + 1).toFloat() }
        val norm = normalize(raw)
        val similarity = cosineSimilarity(norm, norm)
        assertEquals(1.0f, similarity, 0.0001f)
    }

    @Test
    fun testOrthogonalVectorsHaveCosineSimilarityZero() {
        val vec1 = normalize(floatArrayOf(1f, 0f, 0f, 0f))
        val vec2 = normalize(floatArrayOf(0f, 1f, 0f, 0f))
        val similarity = cosineSimilarity(vec1, vec2)
        assertEquals(0.0f, similarity, 0.0001f)
    }

    @Test
    fun testSimilarVectorsCrossThreshold() {
        // Enrolled vector
        val enrolled = normalize(FloatArray(192) { 1.0f })
        // Slightly perturbed vector (representing same speaker)
        val liveSample = normalize(FloatArray(192) { 1.0f + (if (it % 2 == 0) 0.05f else -0.05f) })

        val similarity = cosineSimilarity(enrolled, liveSample)
        val threshold = 0.68f
        assertTrue("Expected similarity ($similarity) >= threshold ($threshold)", similarity >= threshold)
    }

    @Test
    fun testDissimilarVectorsFailThreshold() {
        // Enrolled vector
        val enrolled = normalize(FloatArray(192) { if (it < 96) 1.0f else 0.0f })
        // Different speaker pattern
        val stranger = normalize(FloatArray(192) { if (it >= 96) 1.0f else 0.0f })

        val similarity = cosineSimilarity(enrolled, stranger)
        val threshold = 0.68f
        assertTrue("Expected stranger similarity ($similarity) < threshold ($threshold)", similarity < threshold)
    }
}
