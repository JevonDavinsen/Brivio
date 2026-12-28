package com.brivio.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Cincin progres (donut) dengan teks di tengah dan label di bawah. */
@Composable
fun RingStat(
    progress: Float?,
    center: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 84.dp,
    stroke: Dp = 10.dp,
) {
    val anim by animateFloatAsState((progress ?: 0f).coerceIn(0f, 1f), tween(700), label = "ring")
    val track = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(size)) {
                val s = Stroke(width = stroke.toPx(), cap = StrokeCap.Round)
                val inset = stroke.toPx() / 2
                val arcSize = androidx.compose.ui.geometry.Size(this.size.width - inset * 2, this.size.height - inset * 2)
                val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                drawArc(track, 0f, 360f, false, topLeft, arcSize, style = s)
                if (anim > 0f) drawArc(color, -90f, 360f * anim, false, topLeft, arcSize, style = s)
            }
            Text(center, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
        }
        if (label.isNotEmpty()) {
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Satu baris grafik batang horizontal: nama · batang · nilai. */
@Composable
fun BarRow(
    label: String,
    fraction: Float,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    val anim by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "bar")
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(0.38f),
        )
        Box(
            Modifier
                .weight(0.47f)
                .height(12.dp)
                .clip(RoundedCornerShape(50))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) {
            if (anim > 0f) {
                Box(Modifier.fillMaxWidth(anim.coerceAtLeast(0.04f)).fillMaxHeight().clip(RoundedCornerShape(50)).background(color))
            }
        }
        Row(Modifier.weight(0.15f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
            trailing?.invoke()
            Text(value, style = MaterialTheme.typography.labelMedium, color = color, textAlign = TextAlign.End)
        }
    }
}

/** Batang bertumpuk dua warna (mis. diterima vs diabaikan). */
@Composable
fun SplitBar(a: Int, b: Int, colorA: Color, colorB: Color, modifier: Modifier = Modifier) {
    val total = (a + b).coerceAtLeast(1)
    Row(
        modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        if (a > 0) Box(Modifier.weight(a.toFloat() / total).fillMaxHeight().background(colorA))
        if (b > 0) Box(Modifier.weight(b.toFloat() / total).fillMaxHeight().background(colorB))
    }
}

/** Keterangan warna kecil: ● Label */
@Composable
fun Legend(items: List<Pair<String, Color>>, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        items.forEach { (text, color) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(color))
                Text(
                    " $text",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Grafik batang vertikal sederhana dengan nilai 0..1. */
@Composable
fun ColumnChart(values: List<Double>, color: Color, highlight: Color, modifier: Modifier = Modifier, height: Dp = 110.dp) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier.fillMaxWidth().height(height),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        values.forEachIndexed { i, v ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(track),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(v.toFloat().coerceIn(0.03f, 1f))
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (v >= 0.999) highlight else color),
                    )
                }
                Text(
                    "${i + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}
