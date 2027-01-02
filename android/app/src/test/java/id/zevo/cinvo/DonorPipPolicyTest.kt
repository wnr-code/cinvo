package id.zevo.cinvo

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DonorPipPolicyTest {
    @Test fun pipRequiresSupportedDeviceVerifiedEntitlementAndActivePlayback() {
        assertTrue(canEnterDonorPip(26,true,true,true))
        assertFalse(canEnterDonorPip(25,true,true,true))
        assertFalse(canEnterDonorPip(35,false,true,true))
        assertFalse(canEnterDonorPip(35,true,false,true))
        assertFalse(canEnterDonorPip(35,true,true,false))
    }
}
