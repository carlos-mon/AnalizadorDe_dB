package com.barrientos.analizadordedb

import android.Manifest
import android.app.DatePickerDialog
import android.content.Context
import android.content.pm.PackageManager
import android.media.
AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.widget.DatePicker
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.log10
import kotlin.math.sqrt

// --- COLORES ---
val ColorFondo = Color(0xFFE3F2FD)
val ColorPrimario = Color(0xFF4FC3F7)
val ColorVerde = Color(0xFFAED581)
val ColorNaranja = Color(0xFFFFB74D)
val ColorRojo = Color(0xFFE57373)
val ColorGrisOscuro = Color(0xFF37474F)
val GradienteSplash = Brush.verticalGradient(colors = listOf(Color(0xFF29B6F6), Color(0xFF0288D1)))

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AppNavegacion()
            }
        }
    }
}

// --- NAVEGACIÓN PRINCIPAL ---
@Composable
fun AppNavegacion() {
    var pantallaActual by remember { mutableStateOf("splash") }
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val dao = database.medicionDao()

    when (pantallaActual) {
        "splash" -> PantallaSplash(onTimeout = { pantallaActual = "inicio" })
        "inicio" -> PantallaPrincipal(dao = dao, onIrHistorial = { pantallaActual = "historial" })
        "historial" -> PantallaHistorial(dao = dao, onVolver = { pantallaActual = "inicio" })
    }
}

// --- PANTALLA 0: SPLASH SCREEN (PRESENTACIÓN) ---
@Composable
fun PantallaSplash(onTimeout: () -> Unit) {
    LaunchedEffect(Unit) {
        delay(6000)
        onTimeout()
    }

    Box(
        modifier = Modifier.fillMaxSize().background(brush = GradienteSplash),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(32.dp)) {
            Icon(imageVector = Icons.Default.Info, contentDescription = null, tint = Color.White, modifier = Modifier.size(80.dp))
            Spacer(modifier = Modifier.height(24.dp))
            Text(text = "Analizador de dB", style = MaterialTheme.typography.displaySmall, color = Color.White, fontWeight = FontWeight.Bold)
            Spacer(modifier = Modifier.height(48.dp))
            TarjetaCredito(titulo = "Diseñado por:", contenido = "Alumno Carlos Barrientos")
            Spacer(modifier = Modifier.height(16.dp))
            TarjetaCredito(titulo = "Asignatura:", contenido = "Funciones y Matrices")
            Spacer(modifier = Modifier.height(16.dp))
            TarjetaCredito(titulo = "Profesor:", contenido = "Lorenzo Albanés")
            Spacer(modifier = Modifier.height(16.dp))
            TarjetaCredito(titulo = "Institución:", contenido = "INACAP Apoquindo")
            Spacer(modifier = Modifier.height(48.dp))
            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
fun TarjetaCredito(titulo: String, contenido: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = titulo, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp)
        Text(text = contenido, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center)
    }
}

// --- PANTALLA 1: MEDICIÓN EN TIEMPO REAL ---
@Composable
fun PantallaPrincipal(dao: MedicionDao, onIrHistorial: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var decibeles by remember { mutableDoubleStateOf(0.0) }
    var formaDeOnda by remember { mutableStateOf(floatArrayOf()) }
    var umbralAlerta by remember { mutableFloatStateOf(80f) }
    var ultimoTiempoAlerta by remember { mutableLongStateOf(0L) }

    val toneGenerator = remember { ToneGenerator(AudioManager.STREAM_ALARM, 100) }

    val audioEngine = remember { AudioEngine() }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { isGranted ->
        if (isGranted) audioEngine.startListening({ db -> decibeles = db }, { w -> formaDeOnda = w })
    }

    LaunchedEffect(decibeles) {
        if (decibeles > umbralAlerta) {
            val tiempoActual = System.currentTimeMillis()
            if (tiempoActual - ultimoTiempoAlerta > 2000) {
                ultimoTiempoAlerta = tiempoActual
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                    vibratorManager.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                }
                vibrator.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
                toneGenerator.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 600)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            audioEngine.startListening({ db -> decibeles = db }, { w -> formaDeOnda = w })
        } else {
            permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) { onDispose { audioEngine.stopListening() } }

    Surface(modifier = Modifier.fillMaxSize(), color = ColorFondo) {
        Column(modifier = Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Card(colors = CardDefaults.cardColors(containerColor = ColorPrimario), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Text("Monitor de Ruido TEA", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.padding(16.dp).align(Alignment.CenterHorizontally))
            }
            Osciloscopio(onda = formaDeOnda)
            Spacer(modifier = Modifier.height(20.dp))
            IndicadorCircular(dbValue = decibeles, umbral = umbralAlerta)
            Spacer(modifier = Modifier.height(20.dp))
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Alerta sonora a los: ${umbralAlerta.toInt()} dB", fontWeight = FontWeight.Bold)
                    Slider(value = umbralAlerta, onValueChange = { umbralAlerta = it }, valueRange = 40f..100f, colors = SliderDefaults.colors(thumbColor = ColorPrimario, activeTrackColor = ColorPrimario))
                }
            }
            Spacer(modifier = Modifier.weight(1f))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Button(onClick = { val (fecha, hora, timestamp) = obtenerFechaHoraCompleta(); scope.launch { dao.insertar(Medicion(decibeles = decibeles, fecha = fecha, hora = hora, timestamp = timestamp)) } }, colors = ButtonDefaults.buttonColors(containerColor = ColorVerde), shape = RoundedCornerShape(50)) { Icon(Icons.Default.Add, null); Text(" Guardar") }
                Button(onClick = onIrHistorial, colors = ButtonDefaults.buttonColors(containerColor = ColorPrimario), shape = RoundedCornerShape(50)) { Icon(Icons.Default.List, null); Text(" Análisis") }
            }
        }
    }
}

// --- PANTALLA 2: HISTORIAL Y CONSULTAS ---
@Composable
fun PantallaHistorial(dao: MedicionDao, onVolver: () -> Unit) {
    val scope = rememberCoroutineScope()
    val contexto = LocalContext.current
    val historialCompleto by dao.obtenerTodas().collectAsState(initial = emptyList())
    var fechaInicio by remember { mutableStateOf<Long?>(null) }
    var fechaFin by remember { mutableStateOf<Long?>(null) }

    val historialFiltrado = remember(historialCompleto, fechaInicio, fechaFin) {
        if (fechaInicio == null || fechaFin == null) historialCompleto
        else historialCompleto.filter { it.timestamp in fechaInicio!!..fechaFin!! }
    }

    val promedio = if (historialFiltrado.isNotEmpty()) historialFiltrado.map { it.decibeles }.average() else 0.0
    val peakMaximo = if (historialCompleto.isNotEmpty()) historialCompleto.maxByOrNull { it.decibeles } else null

    fun mostrarCalendario(esInicio: Boolean) {
        val c = Calendar.getInstance()
        DatePickerDialog(contexto, { _, y, m, d ->
            val cal = Calendar.getInstance().apply { set(y, m, d) }
            if (esInicio) { cal.set(Calendar.HOUR_OF_DAY, 0); fechaInicio = cal.timeInMillis }
            else { cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59); fechaFin = cal.timeInMillis }
        }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
    }

    Surface(modifier = Modifier.fillMaxSize(), color = Color.White) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(modifier = Modifier.fillMaxWidth().background(ColorPrimario).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onVolver) { Icon(Icons.Default.ArrowBack, "Volver", tint = Color.White) }
                Text("Estadísticas", style = MaterialTheme.typography.titleLarge, color = Color.White, fontWeight = FontWeight.Bold)
            }

            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFFF5F5F5)), modifier = Modifier.fillMaxWidth().padding(16.dp), elevation = CardDefaults.cardElevation(4.dp)) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("🔊 Peak Máximo:", fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(8.dp))
                        if (peakMaximo != null) {
                            Text("${"%.1f".format(peakMaximo.decibeles)} dB", color = ColorRojo, fontWeight = FontWeight.Bold)
                            Text(" (${peakMaximo.fecha})", fontSize = 12.sp, color = Color.Gray)
                        } else Text("--")
                    }
                    Spacer(modifier = Modifier.height(8.dp)); Divider(); Spacer(modifier = Modifier.height(8.dp))

                    Text("Filtrar por Fechas:", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        OutlinedButton(onClick = { mostrarCalendario(true) }) { Text(if(fechaInicio != null) formatearFechaCorta(fechaInicio!!) else "Desde") }
                        OutlinedButton(onClick = { mostrarCalendario(false) }) { Text(if(fechaFin != null) formatearFechaCorta(fechaFin!!) else "Hasta") }
                    }
                }
            }
            LazyColumn(modifier = Modifier.padding(horizontal = 16.dp)) {
                items(historialFiltrado) {
                    ItemHistorial(medicion = it)
                }
            }
        }
    }
}

// --- COMPONENTES REUTILIZABLES ---
@Composable
fun ItemHistorial(medicion: Medicion) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = ColorFondo)) {
        Row(modifier = Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("${medicion.fecha} - ${medicion.hora}", fontWeight = FontWeight.Bold)
                Text("ID: ${medicion.id}", fontSize = 10.sp, color = Color.Gray)
            }
            Text("%.1f dB".format(medicion.decibeles), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = if(medicion.decibeles > 80) ColorRojo else ColorVerde)
        }
    }
}

@Composable
fun Osciloscopio(onda: FloatArray) {
    Box(modifier = Modifier.fillMaxWidth().height(100.dp).background(Color(0xFF263238), RoundedCornerShape(12.dp)).padding(4.dp)) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val midY = size.height / 2
            if (onda.isNotEmpty()) {
                val path = Path().apply { moveTo(0f, midY) }
                val stepX = size.width / onda.size
                for (i in onda.indices) {
                    path.lineTo(i * stepX, midY - (onda[i] * size.height * 0.8f))
                }
                drawPath(path, Color(0xFF80DEEA), style = Stroke(3f))
            }
        }
    }
}

@Composable
fun IndicadorCircular(dbValue: Double, umbral: Float) {
    val color by animateColorAsState(targetValue = if (dbValue < umbral - 20) ColorVerde else if (dbValue < umbral) ColorNaranja else ColorRojo, label = "colorIndicator")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(180.dp).shadow(10.dp, CircleShape).background(color, CircleShape)) {
        Box(modifier = Modifier.size(160.dp).background(Color.White.copy(0.2f), CircleShape))
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("%.0f".format(dbValue), style = MaterialTheme.typography.displayLarge, color = Color.White, fontWeight = FontWeight.Bold)
            Text("dB SPL", color = Color.White)
        }
    }
}

// --- UTILIDADES ---
fun formatearFechaCorta(timestamp: Long): String = SimpleDateFormat("dd/MM/yy", Locale.getDefault()).format(Date(timestamp))

fun obtenerFechaHoraCompleta(): Triple<String, String, Long> {
    val cal = Calendar.getInstance()
    val fecha = SimpleDateFormat("dd/MM/yyyy", Locale.getDefault()).format(cal.time)
    val hora = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(cal.time)
    val timestamp = cal.timeInMillis
    return Triple(fecha, hora, timestamp)
}

// --- MOTOR DE AUDIO ---
class AudioEngine {
    private var isRecording = false
    private var audioRecord: AudioRecord? = null
    private val minBufferSize = AudioRecord.getMinBufferSize(44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)

    fun startListening(onDb: (Double) -> Unit, onWave: (FloatArray) -> Unit) {
        if (isRecording || minBufferSize < 0) return
        try {
            audioRecord = AudioRecord(MediaRecorder.AudioSource.MIC, 44100, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, minBufferSize)
            audioRecord?.startRecording()
            isRecording = true
            Thread {
                val buffer = ShortArray(minBufferSize)
                var tick = 0
                while (isRecording) {
                    val read = audioRecord?.read(buffer, 0, minBufferSize) ?: 0
                    if (read > 0) {
                        var sum = 0.0
                        for (i in 0 until read) { sum += buffer[i] * buffer[i] }
                        val rms = sqrt(sum / read)
                        val db = if (rms > 0) 20 * log10(rms) + 10 else 0.0
                        onDb(db)
                        tick++
                        if (tick % 4 == 0) {
                            val waveData = FloatArray(80) { i -> val index = i * (read / 80); if (index < read) buffer[index] / 32767f else 0f }
                            onWave(waveData)
                        }
                    }
                }
            }.start()
        } catch (e: SecurityException) {
            e.printStackTrace()
        }
    }

    fun stopListening() {
        if (!isRecording) return
        isRecording = false
        try {
            audioRecord?.stop()
            audioRecord?.release()
            audioRecord = null
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
