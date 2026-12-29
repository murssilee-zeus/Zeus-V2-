package com.zeus.v2

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

private const val LOW_HZ = 18f
private const val HIGH_HZ = 20000f
private const val POINTS = 160
private const val BARS = 24

/** Parte de arriba del Epicenter: EQ y barras a la izquierda, subwoofer a la derecha. */
@Composable
internal fun EpicenterHeader(vm: EqViewModel, p: PunchViewModel) {
    val active = p.epicenterEnabled && p.epicenterAmount > 0f
    val hit = rememberBassHit(active, p.meterEpicenterRmsDbfs)
    val speaker: @Composable (Modifier) -> Unit = { m ->
        androidx.compose.foundation.layout.Box(m, contentAlignment = Alignment.Center) {
            EpicenterSubwoofer(active = active, levelDbfs = p.meterEpicenterRmsDbfs)
        }
    }
    Column(
        Modifier.fillMaxWidth().background(Color.Black, RoundedCornerShape(10.dp)).padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "RECONSTRUCCIÓN\nDE GRAVES 18Hz–150Hz",
                color = Color.White,
                fontSize = 10.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Black
            )
            GradientLine(Color(0xFF0B4BB0), Color(0xFFC86BE8), Modifier.weight(1f).padding(start = 12.dp))
        }
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 420.dp) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Scope(vm, p, hit, Modifier.weight(1.35f))
                    speaker(Modifier.weight(1f))
                }
            } else {
                // Pantalla angosta: uno debajo del otro para que se sigan viendo bien.
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Scope(vm, p, hit, Modifier.fillMaxWidth())
                    speaker(Modifier.fillMaxWidth())
                }
            }
        }
        GradientLine(Color(0xFF5EE7E7), Color(0xFF0B4BB0))
    }
}

@Composable
private fun GradientLine(from: Color, to: Color, modifier: Modifier = Modifier.fillMaxWidth()) {
    Canvas(modifier.height(8.dp)) {
        val r = size.height / 2
        drawLine(Brush.horizontalGradient(listOf(from, to)), Offset(r, r), Offset(size.width - r, r), 2.dp.toPx())
        drawCircle(from, r, Offset(r, r))
        drawCircle(to, r, Offset(size.width - r, r))
    }
}

private fun frequencyAt(t: Float): Float = LOW_HZ * (HIGH_HZ / LOW_HZ).pow(t)

private fun positionOf(hz: Float): Float =
    (ln(hz.coerceIn(LOW_HZ, HIGH_HZ) / LOW_HZ) / ln(HIGH_HZ / LOW_HZ)).coerceIn(0f, 1f)

/** Misma aproximación que la curva morada del EQ principal. */
private fun bandGain(band: EqBand, hz: Float): Float {
    val ratio = ln(hz / band.frequency.coerceAtLeast(1f))
    val width = (1f / band.q.coerceAtLeast(0.1f)).coerceAtMost(3f)
    return band.gain * exp(-(ratio * ratio) / (2f * width * width))
}

/**
 * Dibujo del realce que piden las perillas del Epicenter (es una guía visual, no una medición):
 * Power = altura, Subgrave = posición, Depth = ancho y Harmonics = segunda loma una octava arriba.
 */
private fun epicenterGain(p: PunchViewModel, hz: Float): Float {
    if (!p.epicenterEnabled || p.epicenterAmount <= 0f) return 0f
    val height = p.epicenterAmount / 12f * 10f
    val width = 0.25f + p.epicenterDepth / 100f * 0.55f
    fun lobe(center: Float, peak: Float): Float {
        val ratio = ln(hz / center)
        return peak * exp(-(ratio * ratio) / (2f * width * width))
    }
    return lobe(p.epicenterFrequencyHz, height) +
        lobe(p.epicenterFrequencyHz * 2f, height * p.epicenterHarmonics / 100f * 0.6f)
}

@Composable
private fun Scope(vm: EqViewModel, p: PunchViewModel, hit: Float, modifier: Modifier) {
    val bands = vm.bands.filter { it.enabled && it.filterType != EqBand.FilterType.BYPASS }
    val spectrum = vm.spectrum
    Column(modifier.background(Color(0xFF09121F), RoundedCornerShape(10.dp)).padding(6.dp)) {
        Canvas(
            Modifier.fillMaxWidth().height(130.dp)
                .semantics { contentDescription = "Curva del ecualizador y espectro" }
        ) {
            fun x(t: Float) = t * size.width
            // Escala de +/-12 dB con el cero a la mitad.
            fun y(db: Float) = size.height / 2 - db.coerceIn(-12f, 12f) / 12f * (size.height / 2 - 6.dp.toPx())

            for (i in 1..3) {
                drawLine(Color(0xFF14263A), Offset(0f, size.height * i / 4), Offset(size.width, size.height * i / 4), 1f)
            }

            // Una mancha de color por cada banda que se haya movido.
            bands.filter { kotlin.math.abs(it.gain) >= 0.1f }.forEach { band ->
                val area = Path().apply {
                    moveTo(0f, y(0f))
                    for (i in 0..POINTS) {
                        val t = i.toFloat() / POINTS
                        lineTo(x(t), y(bandGain(band, frequencyAt(t))))
                    }
                    lineTo(size.width, y(0f))
                    close()
                }
                drawPath(area, band.color.copy(alpha = 0.42f))
            }

            val epicOn = p.epicenterEnabled && p.epicenterAmount > 0f
            if (epicOn) {
                val area = Path().apply {
                    moveTo(0f, y(0f))
                    for (i in 0..POINTS) {
                        val t = i.toFloat() / POINTS
                        lineTo(x(t), y(epicenterGain(p, frequencyAt(t))))
                    }
                    lineTo(size.width, y(0f))
                    close()
                }
                // Drive sube la intensidad del color; el golpe la hace latir.
                drawPath(area, Color(0xFFFFC857).copy(alpha = 0.25f + p.epicenterDrive / 100f * 0.3f + hit * 0.3f))
                // Sweep: hasta dónde escucha el detector.
                val sweepX = x(positionOf(p.epicenterSweepHz))
                drawLine(
                    Color(0xFF5EE7FF), Offset(sweepX, 0f), Offset(sweepX, size.height), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()))
                )
            }

            if (spectrum.size > 1) {
                val live = Path()
                spectrum.forEachIndexed { i, db ->
                    val px = x(i.toFloat() / (spectrum.size - 1))
                    val py = size.height * (1f - ((db + 60f) / 66f).coerceIn(0f, 1f))
                    if (i == 0) live.moveTo(px, py) else live.lineTo(px, py)
                }
                drawPath(live, Color(0xFFBFE9FF).copy(alpha = 0.55f), style = Stroke(1.dp.toPx()))
            }

            val total = Path()
            for (i in 0..POINTS) {
                val t = i.toFloat() / POINTS
                val hz = frequencyAt(t)
                var gain = epicenterGain(p, hz)
                bands.forEach { gain += bandGain(it, hz) }
                if (i == 0) total.moveTo(x(t), y(gain)) else total.lineTo(x(t), y(gain))
            }
            drawPath(total, Color(0xFFFFF1A8), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))

            bands.filter { kotlin.math.abs(it.gain) >= 1f }.forEach { band ->
                val hz = band.frequency
                var gain = epicenterGain(p, hz)
                bands.forEach { gain += bandGain(it, hz) }
                val center = Offset(x(positionOf(hz)), y(gain))
                drawCircle(Color.White, 4.5.dp.toPx(), center)
                drawCircle(band.color, 3.2.dp.toPx(), center)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("20", "60", "200", "600", "2k", "6k", "20k").forEach {
                Text(it, color = Color(0xFF8FB3C9), fontSize = 7.sp)
            }
        }

        // Las barras golpean junto con el cono; el espectro les da su forma.
        Canvas(Modifier.fillMaxWidth().height(58.dp).padding(top = 4.dp)) {
            val slot = size.width / BARS
            for (bar in 0 until BARS) {
                var level = 0f
                if (spectrum.isNotEmpty()) {
                    val from = bar * spectrum.size / BARS
                    val to = maxOf(from + 1, (bar + 1) * spectrum.size / BARS).coerceAtMost(spectrum.size)
                    var peak = -80f
                    for (i in from until to) peak = maxOf(peak, spectrum[i])
                    level = ((peak + 60f) / 60f).coerceIn(0f, 1f)
                }
                level = hit * (0.45f + 0.55f * level)
                val barHeight = maxOf(3.dp.toPx(), size.height * level)
                val color = when {
                    bar < 8 -> Color(0xFFFFC857)
                    bar < 16 -> Color(0xFFB47CFF)
                    else -> Color(0xFF5EE7FF)
                }
                drawRoundRect(
                    color,
                    Offset(bar * slot + slot * 0.2f, size.height - barHeight),
                    Size(slot * 0.6f, barHeight),
                    CornerRadius(3.dp.toPx())
                )
            }
        }
    }
}
