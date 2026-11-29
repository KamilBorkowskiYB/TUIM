package com.g2jackob.tuim.data.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DevelopmentConnectionBuilderTest {
    @Test
    fun `accepts private IPv4 ranges for device development`() {
        assertTrue(isPrivateIpv4Address("10.0.2.2"))
        assertTrue(isPrivateIpv4Address("172.31.255.255"))
        assertTrue(isPrivateIpv4Address("192.168.0.52"))
    }

    @Test
    fun `rejects public and invalid IPv4 addresses`() {
        assertFalse(isPrivateIpv4Address("8.8.8.8"))
        assertFalse(isPrivateIpv4Address("172.32.0.1"))
        assertFalse(isPrivateIpv4Address("192.168.0.256"))
        assertFalse(isPrivateIpv4Address("not-an-ip"))
    }
}
