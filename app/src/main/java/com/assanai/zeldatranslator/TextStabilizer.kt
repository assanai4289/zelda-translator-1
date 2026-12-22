package com.assanai.zeldatranslator

/** ส่งข้อความออกเมื่ออ่านได้นิ่ง 2 รอบติด (เกมพิมพ์ทีละตัว) และไม่ซ้ำกับอันล่าสุด */
class TextStabilizer {
    private var candidate = ""
    private var emitted = ""

    fun offer(raw: String): String? {
        val text = raw.replace(Regex("\\s+"), " ").trim()
        if (text.count { it.isLetter() } < 3) {
            candidate = ""
            return null
        }
        val stable = similar(text, candidate)
        candidate = text
        if (!stable || similar(text, emitted)) return null
        emitted = text
        return text
    }

    fun reset() {
        candidate = ""
        emitted = ""
    }

    /** ยอมให้ OCR อ่านเพี้ยนได้เล็กน้อย แต่ข้อความที่ยาวขึ้นถือว่าเปลี่ยน */
    private fun similar(a: String, b: String): Boolean {
        if (a == b) return true
        val longest = maxOf(a.length, b.length)
        val allowed = longest / 25
        if (kotlin.math.abs(a.length - b.length) > allowed) return false
        var row = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val next = IntArray(b.length + 1)
            next[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + cost)
            }
            row = next
        }
        return row[b.length] <= allowed
    }
}
