package de.firetvstick2k2.nebulastream

internal const val EPG_HOUR = 3600000L

internal fun epgAlternateIds(ids: Set<String>, austria: Boolean): Map<String, String> {
    if (austria) return if ("575368" in ids) mapOf("PULS24.at" to "575368") else emptyMap()
    return buildMap {
        for (id in ids) {
            put(id, id)
            if ('@' !in id && id.endsWith(".de", true)) {
                for (quality in listOf("SD", "HD", "FHD", "UHD")) putIfAbsent("$id@$quality", id)
            }
        }
    }
}

internal fun epgGaps(ids: Set<String>, rows: List<EpgProgramme>, now: Long): Set<String> {
    val grouped = rows.groupBy { it.channelId }
    val end = now / EPG_HOUR * EPG_HOUR + 6 * EPG_HOUR
    return ids.filterTo(mutableSetOf()) { id ->
        var cursor = now
        for (row in grouped[id].orEmpty().sortedBy { it.startMillis }) {
            if (row.startMillis > cursor || cursor >= end) break
            cursor = maxOf(cursor, row.stopMillis)
        }
        cursor < end
    }
}

internal fun supplementEpg(primary: List<EpgProgramme>, extra: List<EpgProgramme>): List<EpgProgramme> {
    val byChannel = primary.groupByTo(mutableMapOf()) { it.channelId }
    for (row in extra) {
        if (row.stopMillis <= row.startMillis || row.title.isBlank()) continue
        val existing = byChannel.getOrPut(row.channelId) { mutableListOf() }
        if (existing.none { it.startMillis < row.stopMillis && row.startMillis < it.stopMillis })
            existing.add(row)
    }
    return byChannel.values.flatten().sortedBy { it.startMillis }
}
