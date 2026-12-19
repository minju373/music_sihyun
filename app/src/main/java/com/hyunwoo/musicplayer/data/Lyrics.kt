package com.hyunwoo.musicplayer.data

/** 가사 한 줄. [timeMs]가 null이면 시간 정보 없는 일반 텍스트 줄이다. */
data class LyricLine(val text: String, val timeMs: Long? = null)

/**
 * 가사 텍스트 파싱.
 *
 * 기본은 시간 정보 없는 일반 텍스트다. 줄 앞의 [mm:ss.xx] 태그가 있으면
 * .lrc 동기화 가사로 보고 시간과 함께 담는다 (한 줄에 태그가 여러 개면 각각 한 줄로 펼친다).
 */
object Lyrics {

    private val timeTag = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String): List<LyricLine> {
        val lines = mutableListOf<LyricLine>()
        raw.lineSequence().forEach { rawLine ->
            val tags = timeTag.findAll(rawLine).toList()
            if (tags.isEmpty()) {
                lines += LyricLine(rawLine)
            } else {
                val text = rawLine.replace(timeTag, "").trim()
                tags.forEach { tag ->
                    val min = tag.groupValues[1].toLong()
                    val sec = tag.groupValues[2].toLong()
                    val frac = tag.groupValues[3].padEnd(3, '0').take(3).toLongOrNull() ?: 0L
                    lines += LyricLine(text, (min * 60 + sec) * 1000 + frac)
                }
            }
        }
        // 동기화 가사는 시간순 정렬, 일반 텍스트는 원래 순서 유지
        return if (lines.any { it.timeMs != null }) {
            lines.sortedBy { it.timeMs ?: Long.MAX_VALUE }
        } else {
            lines
        }
    }

    fun isSynced(lines: List<LyricLine>): Boolean = lines.any { it.timeMs != null }

    fun formatLrcTime(ms: Long): String {
        val totalSec = ms.coerceAtLeast(0) / 1000
        val centi = (ms.coerceAtLeast(0) % 1000) / 10
        return String.format(java.util.Locale.US, "[%02d:%02d.%02d]", totalSec / 60, totalSec % 60, centi)
    }

    /**
     * 일반 텍스트 가사를 곡 길이에 맞춰 대략 배분한 .lrc로 만든다.
     * 줄마다 같은 간격으로 시간을 나누는 거라 정확하지 않고, 탭 싱크로 다듬기 전 출발점이다.
     * 이미 동기화 가사이거나 곡 길이를 모르면 원본을 그대로 돌려준다.
     */
    fun autoSync(raw: String, durationMs: Long): String {
        val lines = parse(raw)
        if (lines.isEmpty() || isSynced(lines) || durationMs <= 0) return raw
        return lines.mapIndexed { i, line ->
            val stamp = durationMs * i / lines.size
            "${formatLrcTime(stamp)}${line.text}"
        }.joinToString("\n")
    }

    /**
     * 현재 재생 위치에 해당하는 줄 번호.
     * - 동기화 가사: 시간이 지난 마지막 줄
     * - 일반 텍스트: 곡 길이를 줄 수로 나눈 대략적인 위치 (정확하지 않음)
     */
    fun currentLineIndex(lines: List<LyricLine>, positionMs: Long, durationMs: Long): Int {
        if (lines.isEmpty()) return -1
        if (isSynced(lines)) {
            var index = -1
            lines.forEachIndexed { i, line ->
                if (line.timeMs != null && line.timeMs <= positionMs) index = i
            }
            return index
        }
        if (durationMs <= 0) return -1
        val ratio = (positionMs.toDouble() / durationMs).coerceIn(0.0, 1.0)
        return (ratio * lines.size).toInt().coerceAtMost(lines.lastIndex)
    }
}
