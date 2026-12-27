package app.pagewise.feature.sync

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class KoSyncHelperTest {
    @Test
    fun computesStableDigestAndPayload() {
        val digest = KoSyncHelper.documentDigest("abc123")
        assertThat(digest).hasLength(32)
        val payload = KoSyncHelper.buildProgressPayload(digest, 0.42, "/ch3", "pixel")
        assertThat(payload).contains("\"percentage\":0.42")
        assertThat(payload).contains("\"device\":\"pixel\"")
    }
}
