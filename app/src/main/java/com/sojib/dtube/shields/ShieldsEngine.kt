package com.sojib.dtube.shields

import android.net.Uri
import com.sojib.dtube.data.SettingsPreferencesRepository
import com.sojib.dtube.database.BlockedDomainEntity
import com.sojib.dtube.database.ShieldsDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

class ShieldsEngine(
    private val shieldsDao: ShieldsDao,
    private val settingsRepository: SettingsPreferencesRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeAdDomains = ConcurrentHashMap.newKeySet<String>()
    private val activeTrackerDomains = ConcurrentHashMap.newKeySet<String>()

    val blockedDomainsFlow: Flow<List<BlockedDomainEntity>> = shieldsDao.observeBlockedDomains()

    init {
        scope.launch {
            seedBuiltInDomains()
            shieldsDao.observeBlockedDomains().collect { list ->
                activeAdDomains.clear()
                activeTrackerDomains.clear()
                list.filter { it.isEnabled }.forEach { entry ->
                    if (entry.category == "TRACKERS") {
                        activeTrackerDomains.add(entry.domain.lowercase())
                    } else {
                        activeAdDomains.add(entry.domain.lowercase())
                    }
                }
            }
        }
    }

    private suspend fun seedBuiltInDomains() {
        val builtIns = listOf(
            BlockedDomainEntity("doubleclick.net", "ADS", true, 0L, true),
            BlockedDomainEntity("googlesyndication.com", "ADS", true, 0L, true),
            BlockedDomainEntity("googleadservices.com", "ADS", true, 0L, true),
            BlockedDomainEntity("adservice.google.com", "ADS", true, 0L, true),
            BlockedDomainEntity("adnxs.com", "ADS", true, 0L, true),
            BlockedDomainEntity("adsrvr.org", "ADS", true, 0L, true),
            BlockedDomainEntity("criteo.com", "ADS", true, 0L, true),
            BlockedDomainEntity("taboola.com", "ADS", true, 0L, true),
            BlockedDomainEntity("outbrain.com", "ADS", true, 0L, true),
            BlockedDomainEntity("pubmatic.com", "ADS", true, 0L, true),
            BlockedDomainEntity("rubiconproject.com", "ADS", true, 0L, true),
            BlockedDomainEntity("openx.net", "ADS", true, 0L, true),
            BlockedDomainEntity("media.net", "ADS", true, 0L, true),
            BlockedDomainEntity("popads.net", "ADS", true, 0L, true),
            BlockedDomainEntity("propellerads.com", "ADS", true, 0L, true),
            BlockedDomainEntity("google-analytics.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("googletagmanager.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("scorecardresearch.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("hotjar.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("mixpanel.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("segment.io", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("amplitude.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("quantserve.com", "TRACKERS", true, 0L, true),
            BlockedDomainEntity("moatads.com", "TRACKERS", true, 0L, true)
        )
        shieldsDao.insertAllIgnore(builtIns)
    }

    fun findMatchedBlockedDomain(
        requestUrl: String,
        shieldsEnabled: Boolean,
        blockTrackers: Boolean
    ): String? {
        if (!shieldsEnabled) return null
        val host = runCatching { Uri.parse(requestUrl).host?.lowercase()?.removePrefix("www.") }.getOrNull()
            ?: return null

        for (domain in activeAdDomains) {
            if (host == domain || host.endsWith(".$domain")) return domain
        }
        if (blockTrackers) {
            for (domain in activeTrackerDomains) {
                if (host == domain || host.endsWith(".$domain")) return domain
            }
        }
        return null
    }

    fun recordBlockedHit(domain: String) {
        scope.launch {
            shieldsDao.incrementHit(domain)
            settingsRepository.incrementBlockedRequests(1L)
        }
    }

    fun toggleDomain(domain: String, enabled: Boolean) {
        scope.launch {
            shieldsDao.setDomainEnabled(domain, enabled)
        }
    }

    fun addCustomDomain(rawDomain: String) {
        val clean = rawDomain.trim()
            .lowercase()
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore('/')
        if (clean.isBlank() || !clean.contains('.')) return
        scope.launch {
            shieldsDao.upsertDomain(
                BlockedDomainEntity(
                    domain = clean,
                    category = "CUSTOM",
                    isEnabled = true,
                    hitCount = 0L,
                    isBuiltIn = false
                )
            )
        }
    }

    fun deleteCustomDomain(domain: String) {
        scope.launch {
            shieldsDao.deleteCustomDomain(domain)
        }
    }

    fun resetStats() {
        scope.launch {
            shieldsDao.resetHitCounts()
            settingsRepository.resetBlockedRequests()
        }
    }
}
