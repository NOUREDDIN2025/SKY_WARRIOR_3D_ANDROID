package dz.skywarrior.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

data class Enemy(var x: Float, var y: Float, var vx: Float, var hp: Int)
data class Shot(var x: Float, var y: Float, var vy: Float, var isMissile: Boolean)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { SkyWarriorApp() }
    }
}

private fun playTone(freqStart: Double, freqEnd: Double, durationMs: Int, volume: Double) {
    Thread {
        val sr = 22050
        val count = (sr * durationMs) / 1000
        val samples = ShortArray(count)
        var phase = 0.0
        for (i in 0 until count) {
            val t = i.toDouble() / count
            val freq = freqStart + (freqEnd - freqStart) * t
            phase += 2.0 * PI * freq / sr
            val env = Math.pow(1.0 - t, 1.5)
            samples[i] = (sin(phase) * env * volume * Short.MAX_VALUE).toInt().toShort()
        }
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sr)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(samples.size * 2)
            .setTransferMode(AudioTrack.MODE_STATIC)
            .build()
        track.write(samples, 0, samples.size)
        track.play()
        Thread.sleep(durationMs.toLong() + 40)
        track.release()
    }.start()
}

@Composable
fun SkyWarriorApp() {
    var started by remember { mutableStateOf(false) }
    val artworkId = remember { 0 } // يُستبدل تلقائياً بـ R.drawable.artwork بعد وضع الصورة

    if (!started) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF0E1726))) {
            val resId = LocalContextId("artwork")
            if (resId != 0) {
                Image(
                    painter = painterResource(id = resId),
                    contentDescription = "SKY WARRIOR 3D",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            Column(
                modifier = Modifier.align(Alignment.BottomCenter).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "SKY WARRIOR 3D - DZ",
                    color = Color(0xFFFFD54F),
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { started = true },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF007229))
                ) {
                    Text("ابدأ المعركة (3 مراحل)", color = Color.White, fontSize = 18.sp)
                }
            }
        }
    } else {
        GameScreen()
    }
}

@Composable
private fun LocalContextId(name: String): Int {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    return remember(name) { ctx.resources.getIdentifier(name, "drawable", ctx.packageName) }
}

@Composable
fun GameScreen() {
    val stages = listOf(
        Triple("المرحلة 1: الصحراء", 8, 3.2f),
        Triple("المرحلة 2: الأطلس", 12, 5.2f),
        Triple("المرحلة 3: العاصفة", 16, 7.5f)
    )
    var stageIdx by remember { mutableStateOf(0) }
    var score by remember { mutableStateOf(0) }
    var playerX by remember { mutableStateOf(0.5f) }
    var moveLeft by remember { mutableStateOf(false) }
    var moveRight by remember { mutableStateOf(false) }
    var tick by remember { mutableStateOf(0L) }

    val enemies = remember { mutableStateListOf<Enemy>() }
    val shots = remember { mutableStateListOf<Shot>() }

    fun spawnStage(idx: Int) {
        enemies.clear()
        val (unusedArg, count, spd) = stages[idx]
        repeat(count) { i ->
            val lane = (i % 6) / 6f + 0.1f
            val row = 0.12f + (i / 6) * 0.12f
            enemies.add(Enemy(lane, row, if (i % 2 == 0) spd else -spd, idx + 1))
        }
    }

    LaunchedEffect(stageIdx) { spawnStage(stageIdx) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(16L)
            if (moveLeft) playerX = (playerX - 0.018f).coerceIn(0.08f, 0.92f)
            if (moveRight) playerX = (playerX + 0.018f).coerceIn(0.08f, 0.92f)

            val speedScale = stages[stageIdx].third / 1000f
            enemies.forEach { e ->
                e.x += e.vx * speedScale
                if (e.x < 0.08f || e.x > 0.92f) e.vx = -e.vx
            }

            val it = shots.iterator()
            while (it.hasNext()) {
                val s = it.next()
                s.y -= if (s.isMissile) 0.032f else 0.048f
                var hit = false
                val eIt = enemies.iterator()
                while (eIt.hasNext()) {
                    val e = eIt.next()
                    if (kotlin.math.abs(s.x - e.x) < 0.06f && kotlin.math.abs(s.y - e.y) < 0.06f) {
                        e.hp -= if (s.isMissile) 2 else 1
                        hit = true
                        if (e.hp <= 0) {
                            eIt.remove()
                            score += 100 * (stageIdx + 1)
                            playTone(170.0, 40.0, 180, 0.45)
                        }
                        break
                    }
                }
                if (hit || s.y < 0f) it.remove()
            }

            if (enemies.isEmpty() && stageIdx < stages.lastIndex) {
                stageIdx += 1
            }
            tick++
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                when (stageIdx) {
                    0 -> Color(0xFF1B3B5A)
                    1 -> Color(0xFF5C2C16)
                    else -> Color(0xFF0B1020)
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val unusedArg = tick

            // الأعداء
            enemies.forEach { e ->
                drawRect(
                    color = if (e.hp > 1) Color(0xFFFF5252) else Color(0xFFFF9800),
                    topLeft = Offset(e.x * w - 36f, e.y * h - 18f),
                    size = androidx.compose.ui.geometry.Size(72f, 36f)
                )
            }

            // المقذوفات
            shots.forEach { s ->
                drawCircle(
                    color = if (s.isMissile) Color(0xFFFFAB40) else Color(0xFF00E5FF),
                    radius = if (s.isMissile) 12f else 8f,
                    center = Offset(s.x * w, s.y * h)
                )
            }

            // طائرة اللاعب + شريط علم الجزائر على الذيل
            val px = playerX * w
            val py = h * 0.80f
            val jet = Path().apply {
                moveTo(px, py - 42f)
                lineTo(px + 54f, py + 24f)
                lineTo(px, py + 10f)
                lineTo(px - 54f, py + 24f)
                close()
            }
            drawPath(jet, color = Color(0xFFCFD8DC))
            drawRect(Color(0xFF007229), Offset(px - 22f, py + 18f), androidx.compose.ui.geometry.Size(22f, 14f))
            drawRect(Color(0xFFFFFFFF), Offset(px, py + 18f), androidx.compose.ui.geometry.Size(22f, 14f))
            drawCircle(Color(0xFFD21034), radius = 5f, center = Offset(px + 4f, py + 25f))
        }

        // شريط المعلومات
        Text(
            text = "${stages[stageIdx].first}  |  النقاط: $score  |  الأهداف: ${enemies.size}",
            color = Color.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.align(Alignment.TopStart).padding(16.dp)
        )

        // أزرار التحكم باللمس
        Row(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { playerX = (playerX - 0.08f).coerceIn(0.08f, 0.92f) }) { Text("◀") }
                Button(onClick = { playerX = (playerX + 0.08f).coerceIn(0.08f, 0.92f) }) { Text("▶") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00ACC1)),
                    onClick = {
                        shots.add(Shot(playerX, 0.74f, -0.048f, false))
                        playTone(1400.0, 340.0, 95, 0.35)
                    }
                ) { Text("ليزر") }
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF6C00)),
                    onClick = {
                        shots.add(Shot(playerX, 0.74f, -0.032f, true))
                        playTone(420.0, 120.0, 220, 0.45)
                    }
                ) { Text("صاروخ") }
            }
        }
    }
}


