package com.example.engine

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.round

object FormulaEvaluator {

    private val numberFormat = DecimalFormat("0.######", DecimalFormatSymbols(Locale.US))
    private val trLocale = Locale.forLanguageTag("tr-TR")

    fun colIndexToLetters(colIndex: Int): String {
        var idx = colIndex
        val sb = StringBuilder()
        while (idx >= 0) {
            sb.append(('A'.code + (idx % 26)).toChar())
            idx = (idx / 26) - 1
        }
        return sb.reverse().toString()
    }

    fun lettersToColIndex(letters: String): Int {
        var result = 0
        for (ch in letters.uppercase(Locale.US)) {
            if (ch !in 'A'..'Z') return -1
            result = result * 26 + (ch - 'A' + 1)
        }
        return result - 1
    }

    fun parseCellRef(ref: String): Pair<Int, Int>? {
        val clean = ref.replace("$", "").trim().uppercase(Locale.US)
        val match = Regex("^([A-Z]+)(\\d+)$").matchEntire(clean) ?: return null
        val col = lettersToColIndex(match.groupValues[1])
        val row = match.groupValues[2].toIntOrNull()?.minus(1) ?: return null
        if (row < 0 || col < 0) return null
        return row to col
    }

    fun evaluateDisplay(
        raw: String,
        getRaw: (row: Int, col: Int) -> String,
        visited: Set<Pair<Int, Int>> = emptySet()
    ): String {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("=")) return raw
        return try {
            val value = evaluateExpression(trimmed.substring(1), getRaw, visited)
            formatValue(value)
        } catch (_: ArithmeticException) {
            "#DIV/0!"
        } catch (_: IllegalStateException) {
            "#CYCLE!"
        } catch (_: Exception) {
            "#ERR"
        }
    }

    private fun formatValue(v: Any?): String = when (v) {
        null -> ""
        is Double -> {
            if (v.isNaN() || v.isInfinite()) "#DIV/0!"
            else if (v == floorVal(v) && abs(v) < 1e12) v.toLong().toString()
            else numberFormat.format(v)
        }
        is Boolean -> if (v) "TRUE" else "FALSE"
        else -> v.toString()
    }

    private fun floorVal(v: Double): Double = kotlin.math.floor(v)

    private fun evaluateToDouble(
        raw: String,
        getRaw: (row: Int, col: Int) -> String,
        visited: Set<Pair<Int, Int>>
    ): Double? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("=")) {
            val res = evaluateExpression(trimmed.substring(1), getRaw, visited)
            return asDouble(res)
        }
        return parseSmartDouble(trimmed)
    }

    private fun parseSmartDouble(s: String): Double? {
        val cleaned = s.trim()
        if (cleaned.isEmpty()) return null
        // Handle unambiguous Turkish/European decimal comma (e.g., "12,5")
        val normalized = if (cleaned.contains(',') && !cleaned.contains('.')) {
            cleaned.replace(',', '.')
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()
    }

    private fun asDouble(value: Any?): Double? = when (value) {
        is Double -> value
        is Number -> value.toDouble()
        is Boolean -> if (value) 1.0 else 0.0
        is String -> parseSmartDouble(value)
        else -> null
    }

    private fun matchesCriteria(cellValue: Any?, criteriaRaw: String): Boolean {
        val trimmed = criteriaRaw.trim()
        val op = when {
            trimmed.startsWith(">=") -> ">="
            trimmed.startsWith("<=") -> "<="
            trimmed.startsWith("<>") -> "<>"
            trimmed.startsWith("=") -> "="
            trimmed.startsWith(">") -> ">"
            trimmed.startsWith("<") -> "<"
            else -> "="
        }
        val rhsStr = if (trimmed.startsWith(op)) trimmed.substring(op.length).trim() else trimmed
        val cellNum = asDouble(cellValue)
        val rhsNum = parseSmartDouble(rhsStr)
        if (cellNum != null && rhsNum != null) {
            return when (op) {
                ">=" -> cellNum >= rhsNum
                "<=" -> cellNum <= rhsNum
                "<>" -> cellNum != rhsNum
                "=" -> cellNum == rhsNum
                ">" -> cellNum > rhsNum
                "<" -> cellNum < rhsNum
                else -> false
            }
        }
        val cellStr = cellValue?.toString().orEmpty().trim()
        return when (op) {
            "=" -> cellStr.equals(rhsStr, ignoreCase = true)
            "<>" -> !cellStr.equals(rhsStr, ignoreCase = true)
            ">" -> cellStr.compareTo(rhsStr, ignoreCase = true) > 0
            "<" -> cellStr.compareTo(rhsStr, ignoreCase = true) < 0
            ">=" -> cellStr.compareTo(rhsStr, ignoreCase = true) >= 0
            "<=" -> cellStr.compareTo(rhsStr, ignoreCase = true) <= 0
            else -> false
        }
    }

    private fun expandRange(rangeExpr: String): List<Pair<Int, Int>> {
        val parts = rangeExpr.split(":")
        if (parts.size == 1) {
            return parseCellRef(parts[0])?.let { listOf(it) } ?: emptyList()
        }
        if (parts.size != 2) return emptyList()
        val a = parseCellRef(parts[0]) ?: return emptyList()
        val b = parseCellRef(parts[1]) ?: return emptyList()
        val r1 = minOf(a.first, b.first)
        val r2 = maxOf(a.first, b.first)
        val c1 = minOf(a.second, b.second)
        val c2 = maxOf(a.second, b.second)
        val out = mutableListOf<Pair<Int, Int>>()
        for (r in r1..r2) {
            for (c in c1..c2) out.add(r to c)
        }
        return out
    }

    private fun evaluateExpression(
        expr: String,
        getRaw: (Int, Int) -> String,
        visited: Set<Pair<Int, Int>>
    ): Any {
        val parser = ExprParser(expr, getRaw, visited)
        val result = parser.parseComparison()
        parser.skipSpaces()
        if (!parser.eof()) throw IllegalArgumentException("Unexpected token")
        return result
    }

    private class ExprParser(
        private val input: String,
        private val getRaw: (Int, Int) -> String,
        private val visited: Set<Pair<Int, Int>>
    ) {
        private var pos = 0

        fun eof(): Boolean = pos >= input.length

        fun skipSpaces() {
            while (pos < input.length && input[pos].isWhitespace()) pos++
        }

        private fun peek(): Char? = if (pos < input.length) input[pos] else null

        private fun consume(ch: Char): Boolean {
            skipSpaces()
            if (peek() == ch) {
                pos++
                return true
            }
            return false
        }

        fun parseComparison(): Any {
            val left = parseAddSub()
            skipSpaces()
            val op = when {
                input.startsWith(">=", pos) -> ">="
                input.startsWith("<=", pos) -> "<="
                input.startsWith("<>", pos) -> "<>"
                input.startsWith("=", pos) -> "="
                input.startsWith(">", pos) -> ">"
                input.startsWith("<", pos) -> "<"
                else -> null
            } ?: return left
            pos += op.length
            val right = parseAddSub()
            val lNum = asDouble(left)
            val rNum = asDouble(right)
            if (lNum != null && rNum != null) {
                return when (op) {
                    ">=" -> lNum >= rNum
                    "<=" -> lNum <= rNum
                    "<>" -> lNum != rNum
                    "=" -> lNum == rNum
                    ">" -> lNum > rNum
                    "<" -> lNum < rNum
                    else -> false
                }
            }
            val lStr = left.toString()
            val rStr = right.toString()
            return when (op) {
                "=" -> lStr.equals(rStr, ignoreCase = true)
                "<>" -> !lStr.equals(rStr, ignoreCase = true)
                else -> lStr.compareTo(rStr, ignoreCase = true).let { cmp ->
                    when (op) {
                        ">" -> cmp > 0
                        "<" -> cmp < 0
                        ">=" -> cmp >= 0
                        "<=" -> cmp <= 0
                        else -> false
                    }
                }
            }
        }

        private fun parseAddSub(): Any {
            var left: Any = parseMulDiv()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '+' -> {
                        pos++
                        val right = parseMulDiv()
                        left = (asDouble(left) ?: 0.0) + (asDouble(right) ?: 0.0)
                    }
                    '-' -> {
                        pos++
                        val right = parseMulDiv()
                        left = (asDouble(left) ?: 0.0) - (asDouble(right) ?: 0.0)
                    }
                    '&' -> {
                        pos++
                        val right = parseMulDiv()
                        left = "${formatValue(left)}${formatValue(right)}"
                    }
                    else -> return left
                }
            }
        }

        private fun parseMulDiv(): Any {
            var left: Any = parsePower()
            while (true) {
                skipSpaces()
                when (peek()) {
                    '*' -> {
                        pos++
                        val right = parsePower()
                        left = (asDouble(left) ?: 0.0) * (asDouble(right) ?: 0.0)
                    }
                    '/' -> {
                        pos++
                        val right = parsePower()
                        val denom = asDouble(right) ?: 0.0
                        if (denom == 0.0) throw ArithmeticException("Divide by zero")
                        left = (asDouble(left) ?: 0.0) / denom
                    }
                    else -> return left
                }
            }
        }

        private fun parsePower(): Any {
            var left: Any = parseUnary()
            skipSpaces()
            if (peek() == '^') {
                pos++
                val right = parsePower()
                left = (asDouble(left) ?: 0.0).pow(asDouble(right) ?: 0.0)
            }
            return left
        }

        private fun parseUnary(): Any {
            skipSpaces()
            if (peek() == '-') {
                pos++
                return -(asDouble(parseUnary()) ?: 0.0)
            }
            if (peek() == '+') {
                pos++
                return asDouble(parseUnary()) ?: 0.0
            }
            return parsePrimary()
        }

        private fun parsePrimary(): Any {
            skipSpaces()
            val ch = peek() ?: throw IllegalArgumentException("Unexpected EOF")
            if (ch == '(') {
                pos++
                val v = parseComparison()
                if (!consume(')')) throw IllegalArgumentException("Missing ')'")
                return v
            }
            if (ch == '"') {
                pos++
                val sb = StringBuilder()
                while (pos < input.length && input[pos] != '"') {
                    sb.append(input[pos++])
                }
                if (pos < input.length) pos++
                return sb.toString()
            }
            if (ch.isDigit() || ch == '.') {
                val start = pos
                while (pos < input.length && (input[pos].isDigit() || input[pos] == '.')) pos++
                return input.substring(start, pos).toDoubleOrNull()
                    ?: throw IllegalArgumentException("Invalid number")
            }
            if (ch.isLetter() || ch == '$') {
                val start = pos
                while (pos < input.length && (input[pos].isLetterOrDigit() || input[pos] == '$' || input[pos] == '_')) {
                    pos++
                }
                val ident = input.substring(start, pos)
                skipSpaces()
                if (peek() == '(') {
                    return parseFunctionCall(ident.uppercase(Locale.US))
                }
                val ref = parseCellRef(ident) ?: when (ident.uppercase(Locale.US)) {
                    "TRUE" -> return true
                    "FALSE" -> return false
                    else -> throw IllegalArgumentException("Unknown identifier $ident")
                }
                if (visited.contains(ref)) throw IllegalStateException("Cycle")
                val cellRaw = getRaw(ref.first, ref.second)
                return evaluateToDouble(cellRaw, getRaw, visited + ref)
                    ?: if (cellRaw.startsWith("=")) evaluateExpression(cellRaw.substring(1), getRaw, visited + ref)
                    else cellRaw
            }
            throw IllegalArgumentException("Unexpected char: $ch")
        }

        private fun splitArgRanges(rawArg: String): List<Any> {
            val trimmed = rawArg.trim()
            if (trimmed.isEmpty()) return emptyList()
            if (trimmed.contains(':') && Regex("^[A-Za-z0-9$]+:[A-Za-z0-9$]+$").matches(trimmed)) {
                return expandRange(trimmed).mapNotNull { cell ->
                    if (visited.contains(cell)) throw IllegalStateException("Cycle")
                    val r = getRaw(cell.first, cell.second)
                    if (r.isBlank()) null else evaluateToDouble(r, getRaw, visited + cell)
                        ?: if (r.startsWith("=")) evaluateExpression(r.substring(1), getRaw, visited + cell)
                        else r
                }
            }
            return listOf(evaluateExpression(trimmed, getRaw, visited))
        }

        private fun readRawArgs(): List<String> {
            consume('(')
            val args = mutableListOf<String>()
            val current = StringBuilder()
            var depth = 0
            var inQuotes = false
            while (pos < input.length) {
                val c = input[pos++]
                when {
                    c == '"' -> {
                        inQuotes = !inQuotes
                        current.append(c)
                    }
                    inQuotes -> current.append(c)
                    c == '(' -> {
                        depth++
                        current.append(c)
                    }
                    c == ')' -> {
                        if (depth == 0) {
                            if (current.isNotBlank() || args.isNotEmpty()) {
                                args.add(current.toString().trim())
                            }
                            return args
                        }
                        depth--
                        current.append(c)
                    }
                    (c == ',' || c == ';') && depth == 0 -> {
                        args.add(current.toString().trim())
                        current.clear()
                    }
                    else -> current.append(c)
                }
            }
            throw IllegalArgumentException("Unclosed function call")
        }

        private fun collectNumbers(args: List<String>): List<Double> {
            val nums = mutableListOf<Double>()
            for (arg in args) {
                for (item in splitArgRanges(arg)) {
                    asDouble(item)?.let { nums.add(it) }
                }
            }
            return nums
        }

        private fun evalArgString(rawArg: String?): String {
            if (rawArg.isNullOrBlank()) return ""
            return formatValue(evaluateExpression(rawArg, getRaw, visited))
        }

        private fun resolveCellRawOrValue(cell: Pair<Int, Int>): Any? {
            if (visited.contains(cell)) throw IllegalStateException("Cycle")
            val r = getRaw(cell.first, cell.second)
            if (r.isBlank()) return ""
            return if (r.startsWith("=")) evaluateExpression(r.substring(1), getRaw, visited + cell)
            else parseSmartDouble(r) ?: r
        }

        private fun parseFunctionCall(name: String): Any {
            val args = readRawArgs()
            return when (name) {
                "SUM", "TOPLA" -> collectNumbers(args).sum()
                "AVERAGE", "AVG", "ORTALAMA" -> {
                    val nums = collectNumbers(args)
                    if (nums.isEmpty()) 0.0 else nums.average()
                }
                "MIN", "MİN" -> collectNumbers(args).minOrNull() ?: 0.0
                "MAX", "MAK" -> collectNumbers(args).maxOrNull() ?: 0.0
                "COUNT", "SAY" -> collectNumbers(args).size.toDouble()
                "COUNTA", "DOLUSAY" -> {
                    var count = 0
                    for (arg in args) {
                        if (arg.isBlank()) continue
                        if (arg.contains(':') && Regex("^[A-Za-z0-9$]+:[A-Za-z0-9$]+$").matches(arg)) {
                            for (cell in expandRange(arg)) {
                                if (getRaw(cell.first, cell.second).isNotBlank()) count++
                            }
                        } else {
                            val v = evaluateExpression(arg, getRaw, visited)
                            if (v.toString().isNotBlank()) count++
                        }
                    }
                    count.toDouble()
                }
                "ABS" -> abs(collectNumbers(args).firstOrNull() ?: 0.0)
                "ROUND" -> {
                    val value = args.getOrNull(0)?.takeIf { it.isNotBlank() }
                        ?.let { asDouble(evaluateExpression(it, getRaw, visited)) } ?: 0.0
                    val digits = args.getOrNull(1)?.takeIf { it.isNotBlank() }
                        ?.let { asDouble(evaluateExpression(it, getRaw, visited))?.toInt() } ?: 0
                    val factor = 10.0.pow(digits.coerceIn(0, 8))
                    round(value * factor) / factor
                }
                "IF", "EĞER" -> {
                    val cond = args.getOrNull(0)?.takeIf { it.isNotBlank() }
                        ?.let { evaluateExpression(it, getRaw, visited) }
                    val truthy = when (cond) {
                        is Boolean -> cond
                        is Double -> cond != 0.0
                        else -> cond?.toString()?.equals("TRUE", ignoreCase = true) == true
                    }
                    if (truthy) args.getOrNull(1)?.takeIf { it.isNotBlank() }
                        ?.let { evaluateExpression(it, getRaw, visited) } ?: ""
                    else args.getOrNull(2)?.takeIf { it.isNotBlank() }
                        ?.let { evaluateExpression(it, getRaw, visited) } ?: ""
                }
                "LEN", "UZUNLUK" -> evalArgString(args.getOrNull(0)).length.toDouble()
                "UPPER", "BÜYÜKHARF" -> evalArgString(args.getOrNull(0)).uppercase(trLocale)
                "LOWER", "KÜÇÜKHARF" -> evalArgString(args.getOrNull(0)).lowercase(trLocale)
                "TRIM", "KIRP" -> evalArgString(args.getOrNull(0)).trim().replace(Regex("\\s+"), " ")
                "CONCAT", "CONCATENATE", "BİRLEŞTİR" -> buildString {
                    for (arg in args) {
                        for (item in splitArgRanges(arg)) {
                            append(formatValue(item))
                        }
                    }
                }
                "COUNTIF", "EĞERSAY" -> {
                    val rangeArg = args.getOrNull(0)?.trim().orEmpty()
                    val criteria = evalArgString(args.getOrNull(1))
                    if (rangeArg.isEmpty()) 0.0
                    else {
                        expandRange(rangeArg).count { cell ->
                            val value = resolveCellRawOrValue(cell)
                            matchesCriteria(value, criteria)
                        }.toDouble()
                    }
                }
                "SUMIF", "ETOPLA" -> {
                    val rangeArg = args.getOrNull(0)?.trim().orEmpty()
                    val criteria = evalArgString(args.getOrNull(1))
                    val sumRangeArg = args.getOrNull(2)?.trim()?.takeIf { it.isNotEmpty() } ?: rangeArg
                    val condCells = expandRange(rangeArg)
                    val sumCells = expandRange(sumRangeArg)
                    var sum = 0.0
                    condCells.forEachIndexed { idx, cell ->
                        val condVal = resolveCellRawOrValue(cell)
                        if (matchesCriteria(condVal, criteria)) {
                            val target = sumCells.getOrNull(idx) ?: return@forEachIndexed
                            sum += asDouble(resolveCellRawOrValue(target)) ?: 0.0
                        }
                    }
                    sum
                }
                else -> throw IllegalArgumentException("Unknown function $name")
            }
        }
    }
}
