package com.example.thegazette.ui.map

import android.content.Context
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import com.example.thegazette.R

/**
 * Векторна карта світу, розбита на країни.
 * Контури — відкриті дані Natural Earth (усі країни світу) у проєкції Natural Earth,
 * кольори — ті самі, що й в оригінальному макеті. Кожен контур підписано ISO-кодом країни.
 *
 * Формат res/raw/world_map_paths.txt:  ключ<TAB>заливка<TAB>обведення<TAB>товщина (dp)<TAB>pathData
 */
class WorldMap(val shapes: List<MapShape>) {

    val countryCodes: List<String> = shapes.map { it.key }.filter { !it.startsWith("_") }.distinct()

    /** Пошук країни за точкою в координатах карти (1000×520). Найменша за площею — пріоритетна (напр. Лесото в ПАР). */
    fun countryAt(point: Offset): String? = shapes
        .asSequence()
        .filter { !it.key.startsWith("_") && it.bounds.contains(point) && it.contains(point) }
        .minByOrNull { it.area }
        ?.key

    companion object {
        /** Розмір області карти (проєкція Natural Earth, увесь світ). */
        const val WIDTH = 1000f
        const val HEIGHT = 520f

        @Volatile
        private var cached: WorldMap? = null

        fun load(context: Context): WorldMap = cached ?: synchronized(this) {
            cached ?: parse(
                context.resources.openRawResource(R.raw.world_map_paths).bufferedReader().use { it.readText() }
            ).also { cached = it }
        }

        fun parse(text: String): WorldMap = WorldMap(
            text.lineSequence()
                .filter { it.isNotBlank() && !it.startsWith("#") }
                .map { line ->
                    val parts = line.split('\t')
                    MapShape(
                        key = parts[0],
                        fill = parseColor(parts[1]),
                        stroke = parseColor(parts[2]),
                        strokeWidth = parts[3].toFloatOrNull() ?: 0f,
                        subPaths = MapGeometry.parseSubPaths(parts[4])
                    )
                }
                .toList()
        )

        /** "#AARRGGBB" або "#RRGGBB" → Color. */
        fun parseColor(hex: String): Color {
            val value = hex.removePrefix("#").toLong(16)
            return if (hex.length > 7) Color(value.toInt()) else Color((0xFF000000 or value).toInt())
        }
    }
}

class MapShape(
    val key: String,
    val fill: Color,
    val stroke: Color,
    val strokeWidth: Float,
    val subPaths: List<SubPath>
) {
    val polygons: List<FloatArray> = subPaths.map { it.points }

    val path: Path = Path().apply {
        subPaths.forEach { sp ->
            val pts = sp.points
            moveTo(pts[0], pts[1])
            var i = 2
            while (i < pts.size) {
                lineTo(pts[i], pts[i + 1]); i += 2
            }
            if (sp.closed) close()
        }
    }

    val bounds: Rect = MapGeometry.bounds(polygons)
    val area: Float = polygons.sumOf { MapGeometry.area(it).toDouble() }.toFloat()

    fun contains(point: Offset): Boolean = polygons.any { MapGeometry.contains(it, point.x, point.y) }
}

/** Частина контуру: точки [x0,y0,x1,y1,…] і чи замкнена вона командою Z. */
class SubPath(val points: FloatArray, val closed: Boolean)

/** Чиста геометрія (без Android-залежностей) — покрита unit-тестами. */
object MapGeometry {

    /** Розбирає pathData з командами M, L, H, V, Z (абсолютні координати). */
    fun parseSubPaths(pathData: String): List<SubPath> {
        val tokens = Regex("[MLHVZmlhvz]|-?\\d*\\.?\\d+(?:[eE]-?\\d+)?").findAll(pathData).map { it.value }.toList()
        val result = mutableListOf<SubPath>()
        val current = ArrayList<Float>()
        var x = 0f
        var y = 0f
        var command = 'M'
        var i = 0

        fun flush(closed: Boolean) {
            if (current.size >= 4) result += SubPath(current.toFloatArray(), closed)
            current.clear()
        }

        while (i < tokens.size) {
            val token = tokens[i]
            if (token.length == 1 && token[0].isLetter()) {
                command = token[0].uppercaseChar()
                i++
                if (command == 'Z') flush(closed = true)
                else if (command == 'M') flush(closed = false)
                continue
            }
            when (command) {
                'M', 'L' -> {
                    x = token.toFloat(); y = tokens[i + 1].toFloat(); i += 2
                    current += x; current += y
                    if (command == 'M') command = 'L'
                }
                'H' -> { x = token.toFloat(); i++; current += x; current += y }
                'V' -> { y = token.toFloat(); i++; current += x; current += y }
                else -> i++
            }
        }
        flush(closed = false)
        return result
    }

    fun parsePolygons(pathData: String): List<FloatArray> = parseSubPaths(pathData).map { it.points }

    /** Перевірка «точка в багатокутнику» (метод променя). */
    fun contains(polygon: FloatArray, px: Float, py: Float): Boolean {
        var inside = false
        val n = polygon.size / 2
        var j = n - 1
        for (k in 0 until n) {
            val xi = polygon[2 * k]; val yi = polygon[2 * k + 1]
            val xj = polygon[2 * j]; val yj = polygon[2 * j + 1]
            if ((yi > py) != (yj > py) && px < (xj - xi) * (py - yi) / (yj - yi) + xi) inside = !inside
            j = k
        }
        return inside
    }

    fun area(polygon: FloatArray): Float {
        var sum = 0f
        val n = polygon.size / 2
        for (k in 0 until n) {
            val next = (k + 1) % n
            sum += polygon[2 * k] * polygon[2 * next + 1] - polygon[2 * next] * polygon[2 * k + 1]
        }
        return kotlin.math.abs(sum) / 2f
    }

    fun bounds(polygons: List<FloatArray>): Rect {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE
        polygons.forEach { p ->
            var k = 0
            while (k < p.size) {
                minX = minOf(minX, p[k]); maxX = maxOf(maxX, p[k])
                minY = minOf(minY, p[k + 1]); maxY = maxOf(maxY, p[k + 1])
                k += 2
            }
        }
        return if (minX > maxX) Rect.Zero else Rect(minX, minY, maxX, maxY)
    }
}
