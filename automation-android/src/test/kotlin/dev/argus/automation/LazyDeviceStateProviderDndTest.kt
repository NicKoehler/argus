package dev.argus.automation

import dev.argus.device.PublicStateReader
import dev.argus.device.StateReader
import dev.argus.engine.model.StateKeys
import dev.argus.engine.runtime.StateReadRequest
import dev.argus.shizuku.ShizukuGatewayStatus
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LazyDeviceStateProviderDndTest {
    @Test
    fun `DND never falls back to the global privileged reader on Android 15 plus`() = runTest {
        val shell = ShellRecorder(settings = mapOf("zen_mode" to "1"))
        val provider = LazyDeviceStateProvider(
            StateReader(shell),
            { ShizukuGatewayStatus.AUTHORIZED },
            CurrentLocationProvider { null },
            publicReader = PublicStateReader(PublicSource(filter = null)),
            privilegedReady = { true },
        )

        val state = provider.current(StateReadRequest(keys = setOf(StateKeys.DND)))

        assertEquals(emptyMap(), state.values)
        assertEquals(emptyList(), shell.calls)
    }

    @Test
    fun `DND never falls back when the public reader is absent`() = runTest {
        val shell = ShellRecorder(settings = mapOf("zen_mode" to "1"))
        val provider = LazyDeviceStateProvider(
            StateReader(shell),
            { ShizukuGatewayStatus.AUTHORIZED },
            CurrentLocationProvider { null },
            privilegedReady = { true },
        )

        val state = provider.current(StateReadRequest(keys = setOf(StateKeys.DND)))

        assertEquals(emptyMap(), state.values)
        assertEquals(emptyList(), shell.calls)
    }
}
