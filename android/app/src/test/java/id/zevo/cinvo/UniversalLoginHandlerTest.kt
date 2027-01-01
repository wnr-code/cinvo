package id.zevo.cinvo

import org.junit.Assert.*
import org.junit.Test

class UniversalLoginHandlerTest {
    @Test fun unsupportedProviderCannotStartOrAffectWeTV() {
        val flow=LoginFlow()
        assertFalse(flow.begin("other"))
        assertTrue(flow.begin("wetv"))
        flow.opened()
        assertFalse(flow.observe("other","signed_in"))
        assertEquals(LoginFlow.Phase.AWAITING_USER,flow.phase)
    }
    @Test fun openAndUnknownDoNotMeanSignedIn() {
        val flow=LoginFlow()
        assertTrue(flow.begin("wetv"))
        assertFalse(flow.begin("wetv"))
        assertFalse(flow.observe("wetv","signed_in"))
        flow.opened()
        assertFalse(flow.observe("wetv","unknown"))
        assertFalse(flow.observe("wetv","signed_out"))
        assertTrue(flow.observe("wetv","signed_in"))
        assertFalse(flow.observe("wetv","signed_in"))
        assertEquals(LoginFlow.Phase.COMPLETED,flow.phase)
    }
    @Test fun cancelledOrFailedFlowsCannotCompleteFromLateObservation() {
        val flow=LoginFlow()
        assertTrue(flow.begin("wetv"));flow.opened();flow.cancel()
        assertFalse(flow.observe("wetv","signed_in"))
        assertTrue(flow.begin("wetv"));flow.failed()
        assertFalse(flow.observe("wetv","signed_in"))
        assertEquals(LoginFlow.Phase.FAILED,flow.phase)
    }
}
