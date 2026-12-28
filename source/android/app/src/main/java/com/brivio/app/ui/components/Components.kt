package com.brivio.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.brivio.app.ui.theme.Brivio

/** Judul besar ala iOS untuk layar tab utama. */
@Composable
fun LargeHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier.padding(top = 12.dp, bottom = 4.dp)) {
        if (subtitle != null) {
            Text(
                subtitle.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(title, style = MaterialTheme.typography.headlineLarge)
    }
}

/** Judul kecil di atas sekelompok kartu. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = modifier.padding(top = 8.dp),
    )
}

/** Emoji di dalam kotak membulat berwarna lembut; warna dipilih tetap dari [key]. */
@Composable
fun EmojiBadge(emoji: String, key: Long, size: Dp = 52.dp, background: Color? = null) {
    val tints = Brivio.colors.tints
    val bg = background ?: tints[(key.mod(tints.size.toLong())).toInt()]
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(bg),
        contentAlignment = Alignment.Center,
    ) {
        Text(emoji, fontSize = (size.value * 0.5f).sp)
    }
}

/** Tanda centang bulat ala iOS (hanya tampilan; status centang diatur oleh baris induknya). */
@Composable
fun RoundCheck(checked: Boolean, size: Dp = 26.dp, color: Color = MaterialTheme.colorScheme.primary) {
    val primary = color
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (checked) Modifier.background(primary)
                else Modifier.border(2.dp, MaterialTheme.colorScheme.outline, CircleShape),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(size * 0.65f))
        }
    }
}

/** Label kecil berbentuk pil. */
@Composable
fun Pill(text: String, color: Color, container: Color, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
