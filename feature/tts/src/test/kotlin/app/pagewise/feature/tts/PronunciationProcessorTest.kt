package app.pagewise.feature.tts

import app.pagewise.core.model.PronunciationRule
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PronunciationProcessorTest {
    @Test
    fun appliesLanguageScopedPronunciationRules() {
        val rules = listOf(
            PronunciationRule("r1", "en", "Cthulhu", "Kuh-thoo-loo"),
            PronunciationRule("r2", "fr", "Paris", "Pah-ree"),
        )
        val out = PronunciationProcessor.applyRules("Cthulhu visits Paris", rules, "en-US")
        assertThat(out).isEqualTo("Kuh-thoo-loo visits Paris")
    }
}
