package com.pinkshare.net

import java.net.Inet4Address
import java.net.NetworkInterface

data class LanAddress(val interfaceName: String, val host: String, val rank: Int)

object LanAddresses {

    // 蜂窝数据、隧道、热点网桥等接口的地址在同一个 Wi‑Fi 下不可达，名字命中即跳过。
    private val virtualPrefixes = listOf(
        "utun", "awdl", "llw", "bridge", "gif", "stf", "ap", "p2p", "docker",
        "veth", "vboxnet", "vmnet", "ham", "zt", "tun", "wg", "ppp", "anpi",
        "rmnet", "ccmni", "radio", "pdp", "wwan", "clat", "v4-", "sit", "dummy", "ifb"
    )

    private val lanPrefixes = listOf("wlan", "wifi", "eth", "en")

    fun collect(excluded: Set<String> = emptySet()): List<LanAddress> {
        val result = ArrayList<LanAddress>()
        runCatching {
            NetworkInterface.getNetworkInterfaces().toList().forEach { nif ->
                if (!nif.isUp || nif.isLoopback) return@forEach
                val name = nif.name ?: return@forEach
                // 模拟器会把 eth0 登记成蜂窝网络，名字明确是局域网的接口不按蜂窝排除。
                val looksLikeLan = lanPrefixes.any { name.startsWith(it, ignoreCase = true) }
                if (name in excluded && !looksLikeLan) return@forEach
                if (virtualPrefixes.any { name.startsWith(it, ignoreCase = true) }) return@forEach
                nif.inetAddresses.toList().forEach { address ->
                    if (address !is Inet4Address || address.isLoopbackAddress || address.isLinkLocalAddress) {
                        return@forEach
                    }
                    result += LanAddress(name, address.hostAddress ?: return@forEach, rankOf(name))
                }
            }
        }
        return result.sortedWith(compareBy({ it.rank }, { it.interfaceName })).distinctBy { it.host }
    }

    private fun rankOf(name: String): Int = when {
        name.startsWith("wlan", ignoreCase = true) || name.startsWith("wifi", ignoreCase = true) -> 0
        name.startsWith("eth", ignoreCase = true) || name.startsWith("en", ignoreCase = true) -> 1
        else -> 2
    }
}
