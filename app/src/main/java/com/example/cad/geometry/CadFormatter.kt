package com.example.cad.geometry

import com.example.cad.model.CadAngleFormat
import com.example.cad.model.CadDocument
import com.example.cad.model.CadUnitFormat
import com.example.cad.model.CadUnits
import com.example.cad.model.DimensionType
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * Pure-Kotlin AutoCAD-compatible unit, angle, and dimension value formatter.
 */
object CadFormatter {

    fun formatLength(
        value: Double,
        units: CadUnits,
        format: CadUnitFormat = CadUnitFormat.DECIMAL,
        precision: Int = 2,
        suppressTrailingZeros: Boolean = false,
        includeUnitSuffix: Boolean = true
    ): String {
        val prec = precision.coerceIn(0, 6)
        val sign = if (value < -1e-9) "-" else ""
        val absVal = abs(value)

        val core = when (format) {
            CadUnitFormat.DECIMAL -> trimZerosIf(String.format(Locale.US, "%.${prec}f", absVal), suppressTrailingZeros)
            CadUnitFormat.SCIENTIFIC -> String.format(Locale.US, "%.${prec}E", absVal)
            CadUnitFormat.FRACTIONAL -> formatFractional(absVal, prec)
            CadUnitFormat.ARCHITECTURAL -> {
                val totalInches = absVal * (units.mmFactor / CadUnits.INCHES.mmFactor)
                val feet = floor(totalInches / 12.0).toInt()
                val remInches = totalInches - feet * 12.0
                return "${sign}${feet}'-${formatFractional(remInches, prec)}\""
            }
            CadUnitFormat.ENGINEERING -> {
                val totalInches = absVal * (units.mmFactor / CadUnits.INCHES.mmFactor)
                val feet = floor(totalInches / 12.0).toInt()
                val remInches = totalInches - feet * 12.0
                val inStr = trimZerosIf(String.format(Locale.US, "%.${prec}f", remInches), suppressTrailingZeros)
                return "${sign}${feet}'-${inStr}\""
            }
        }
        return if (includeUnitSuffix) "$sign$core ${units.shortLabel}" else "$sign$core"
    }

    fun formatAngle(
        angleDeg: Double,
        format: CadAngleFormat = CadAngleFormat.DECIMAL_DEGREES,
        precision: Int = 1,
        clockwise: Boolean = false
    ): String {
        val prec = precision.coerceIn(0, 4)
        var norm = angleDeg % 360.0
        if (norm < 0.0) norm += 360.0
        if (clockwise && norm > 1e-6) norm = (360.0 - norm) % 360.0

        return when (format) {
            CadAngleFormat.DECIMAL_DEGREES -> "${String.format(Locale.US, "%.${prec}f", norm)}°"
            CadAngleFormat.DEG_MIN_SEC -> {
                val d = norm.toInt()
                val minF = (norm - d) * 60.0
                val m = minF.toInt()
                val s = (minF - m) * 60.0
                "${d}d${m}'${String.format(Locale.US, "%.${maxOf(0, prec - 1)}f", s)}\""
            }
            CadAngleFormat.RADIANS -> "${String.format(Locale.US, "%.${(prec + 1).coerceAtMost(5)}f", norm * PI / 180.0)} rad"
            CadAngleFormat.GRADIANS -> "${String.format(Locale.US, "%.${prec}f", norm * (400.0 / 360.0))}g"
        }
    }

    fun formatDimText(
        type: DimensionType,
        value: Double,
        precision: Int,
        units: String,
        unitFormat: CadUnitFormat = CadUnitFormat.DECIMAL,
        cadUnits: CadUnits = CadUnits.MILLIMETERS,
        angleFormat: CadAngleFormat = CadAngleFormat.DECIMAL_DEGREES,
        suppressTrailingZeros: Boolean = false
    ): String {
        if (type == DimensionType.ANGULAR) {
            return formatAngle(value, angleFormat, precision)
        }
        val numStr = formatLength(
            value = value,
            units = cadUnits,
            format = unitFormat,
            precision = precision,
            suppressTrailingZeros = suppressTrailingZeros,
            includeUnitSuffix = false
        )
        val unitTag = if (unitFormat == CadUnitFormat.ARCHITECTURAL || unitFormat == CadUnitFormat.ENGINEERING) "" else " $units"
        return when (type) {
            DimensionType.RADIUS -> "R$numStr$unitTag"
            DimensionType.DIAMETER -> "Ø$numStr$unitTag"
            DimensionType.ARC_LENGTH -> "⌒$numStr$unitTag"
            else -> "$numStr$unitTag"
        }
    }

    fun formatDimText(doc: CadDocument, type: DimensionType, value: Double): String {
        val style = doc.dimensionStyle
        return formatDimText(
            type = type,
            value = value,
            precision = style.decimalPrecision,
            units = style.units.shortLabel,
            unitFormat = doc.unitFormat,
            cadUnits = style.units,
            angleFormat = doc.angleFormat,
            suppressTrailingZeros = style.suppressTrailingZeros
        )
    }

    private fun formatFractional(value: Double, precision: Int): String {
        val denom = 1 shl precision.coerceIn(1, 5) // 1/2 .. 1/32
        val totalTicks = (value * denom).roundToLong()
        val whole = totalTicks / denom
        var num = (totalTicks % denom).toInt()
        var d = denom
        if (num == 0) return whole.toString()
        while (num % 2 == 0 && d > 1) {
            num /= 2
            d /= 2
        }
        return if (whole > 0) "$whole $num/$d" else "$num/$d"
    }

    private fun trimZerosIf(raw: String, trim: Boolean): String {
        if (!trim || !raw.contains('.')) return raw
        return raw.trimEnd('0').trimEnd('.')
    }
}
