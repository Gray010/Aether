package com.gray.player.network

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket

class NasFinderTest {
    private val local = InetAddress.getByName("127.0.0.1")

    @Test
    fun findsWhatListens() = runBlocking {
        ServerSocket(0, 1, local).use { server ->
            assertEquals(listOf("127.0.0.1"), findServers(server.localPort, listOf(local, InetAddress.getByName("127.0.0.2"))).map { it.host })
        }
    }

    @Test
    fun looksAtTheWholeNetworkButItself() {
        val all = sameNetwork(InetAddress.getByName("192.168.1.20")).map { it.hostAddress }
        assertEquals(253, all.size)
        assertEquals("192.168.1.1", all.first())
        assertEquals(false, "192.168.1.20" in all)
    }
}
