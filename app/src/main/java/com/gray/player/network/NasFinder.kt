package com.gray.player.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket

/** A computer or NAS on this network that shares files; [name] is the router's name for it, if it has one. */
data class FoundServer(val host: String, val name: String?)

private const val SMB_PORT = 445

/** Knocks on the file-sharing port of every address in the home network. Unlike asking for announcements, this also finds Windows. */
suspend fun findServers(port: Int = SMB_PORT, addresses: List<InetAddress> = neighbours()): List<FoundServer> = withContext(Dispatchers.IO.limitedParallelism(64)) {
    coroutineScope {
        addresses.map { address ->
            async {
                val open = runCatching { Socket().use { it.connect(InetSocketAddress(address, port), 500) } }.isSuccess
                if (!open) null else FoundServer(address.hostAddress!!, address.canonicalHostName.takeIf { it != address.hostAddress }?.substringBefore('.'))
            }
        }.awaitAll().filterNotNull()
    }
}

/** The other addresses on the Wi-Fi or cable network. Never mobile data or a VPN: those aren't the owner's to knock on. */
private fun neighbours(): List<InetAddress> = NetworkInterface.getNetworkInterfaces().toList()
    .filter { it.isUp && (it.name.startsWith("wlan") || it.name.startsWith("eth")) }
    .flatMap { it.interfaceAddresses }.map { it.address }.filterIsInstance<Inet4Address>().filter { it.isSiteLocalAddress }
    .flatMap(::sameNetwork)

/** The 253 others that share the first three numbers; home networks are rarely bigger. */
internal fun sameNetwork(own: InetAddress): List<InetAddress> =
    (1..254).map { last -> InetAddress.getByAddress(own.address.copyOf().also { it[3] = last.toByte() }) }.filter { it != own }
