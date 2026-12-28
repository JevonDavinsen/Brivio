package com.brivio.app.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import com.brivio.app.ui.components.EmojiBadge
import com.brivio.app.ui.theme.Brivio
import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.brivio.app.brivioApp

object Consent {
    const val KEY_CONSENT_AT = "consent_at"
}

/**
 * Layar pertama: panduan singkat dan info privasi.
 * Setelah tombol Mulai ditekan, aplikasi meminta izin notifikasi (Android 13+) untuk pengingat review.
 */
@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val prefs = context.brivioApp.prefs

    // Selesai setelah izin notifikasi dijawab (diizinkan atau tidak, aplikasi tetap jalan).
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { onDone() }

    fun finish() {
        prefs.edit { putLong(Consent.KEY_CONSENT_AT, System.currentTimeMillis()) }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onDone()
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .size(72.dp)
                    .clip(RoundedCornerShape(22.dp))
                    .background(Brivio.colors.hero),
                contentAlignment = Alignment.Center,
            ) { Text("🎒", fontSize = 36.sp) }
            Column {
                Text("Halo! Ini Brivio 👋", style = MaterialTheme.typography.headlineLarge)
                Text(
                    "Checklist barang yang makin pintar tiap kamu pakai.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StepTile("✅", "Centang barang", 0, Modifier.weight(1f))
                StepTile("🚀", "Tekan Berangkat", 1, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StepTile("📝", "Review singkat", 2, Modifier.weight(1f))
                StepTile("✨", "Saran makin pas", 4, Modifier.weight(1f))
            }

            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Privasi kamu", style = MaterialTheme.typography.titleMedium)
                    InfoRow("🔒", "Semua data tersimpan di HP kamu dan tidak dikirim ke mana pun.")
                    InfoRow("📵", "Tidak mengambil lokasi, kontak, foto, atau data pribadi lain.")
                    InfoRow("🎓", "Brivio dibuat untuk penelitian pre-thesis Computer Science BINUS Semarang. Setelah mencoba, isi Google Form dari peneliti ya.")
                }
            }

            Button(
                onClick = ::finish,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Mulai pakai Brivio", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun StepTile(emoji: String, text: String, tint: Long, modifier: Modifier = Modifier) {
    Card(modifier) {
        Column(Modifier.padding(14.dp)) {
            EmojiBadge(emoji, tint, size = 44.dp)
            Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 10.dp))
        }
    }
}

@Composable
private fun InfoRow(emoji: String, text: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text(emoji, fontSize = 16.sp)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
