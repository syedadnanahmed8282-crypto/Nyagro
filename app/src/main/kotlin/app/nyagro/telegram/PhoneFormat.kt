package app.nyagro.telegram

object PhoneFormat {
    /**
     * Builds the international number from the selected country's dial code and what the person typed.
     * A typed leading "+" or "00" wins over the selected country. A single national trunk "0" is dropped
     * (except for Italy, where it is part of the number).
     */
    fun full(dial: String, typed: String): String {
        val t = typed.trim()
        if (t.startsWith("+")) return "+" + t.filter { it.isDigit() }
        var digits = t.filter { it.isDigit() }
        if (digits.startsWith("00")) return "+" + digits.drop(2)
        if (digits.startsWith("0") && dial != "39") digits = digits.drop(1)
        return "+$dial$digits"
    }
}
