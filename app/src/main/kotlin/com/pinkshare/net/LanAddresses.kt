package com.pinkshare.net

import java.net.Inet4Address
import java.net.NetworkInterface

data class LanAddress(val interfaceName: String, val host: String, val rank: Int)

object LanAddresses {

    private val virtualPrefixes = listOf(
        "utun", "awdl", "llw", "bridge", "gif", "stf", "ap", "p2p", "docker",
        "veth", "vboxnet", "vmnet", "ham", "zt", "tun", "wg", "ppp", "anpi"
    )

    fun collect(): List<LanAddress> {
        val result = ArrayList<LanAddress>()
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().forEach { nif ->
                if (!nif.isUp || nif.isLoopback) return@forEach
                val name = nif.name ?: return@forEach
                if (virtualPrefixes.any { name.startsWith(it, ignoreCase = true) }) return@forEach
                nif.inetAddresses.toList().forEach { address ->
                    if (address !is Inet4Address || address.isLoopbackAddress || address.isLinkLocalAddress) {
                        return@forEach
                    }
                    result += LanAddress(name, address.hostAddress ?: return@forEach, rankOf(name))
                }
            }
        }
        return result.sortedWith(compareBy({ it.rank }, { it.interfaceName }))
    }

    private fun rankOf(name: String): Int = when {
        name.startsWith("wlan", ignoreCase = true) || name.startsWith("wifi", ignoreCase = true) -> 0
        name.startsWith("eth", ignoreCase = true) || name.startsWith("en", ignoreCase = true) -> 1
        else -> 2
    }
}
