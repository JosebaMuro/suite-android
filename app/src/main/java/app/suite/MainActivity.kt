package app.suite

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.suite.core.Resultado
import app.suite.core.Salud
import app.suite.core.Seccion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.IOException

private enum class Pantalla { ARRANQUE, INICIO, CHEQUEO, MODELO }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val app = application as SuiteApp
        setContent {
            val colores = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF8FCBDD)) else lightColorScheme(primary = Color(0xFF1F4E5F))
            MaterialTheme(colorScheme = colores) {
                // Si el proceso ya pasó el autochequeo (por ejemplo, al girar), no se repite.
                var pantalla by rememberSaveable { mutableStateOf(Pantalla.ARRANQUE) }
                if (pantalla == Pantalla.ARRANQUE && app.autochequeo.ultimo.isNotEmpty()) pantalla = Pantalla.INICIO
                if (pantalla != Pantalla.ARRANQUE && app.autochequeo.ultimo.isEmpty()) pantalla = Pantalla.ARRANQUE
                BackHandler(pantalla == Pantalla.CHEQUEO || pantalla == Pantalla.MODELO) { pantalla = Pantalla.INICIO }
                Scaffold { borde ->
                    val m = Modifier.padding(borde)
                    when (pantalla) {
                        Pantalla.ARRANQUE -> Chequeo(app, m, alArrancar = true) { pantalla = Pantalla.INICIO }
                        Pantalla.CHEQUEO -> Chequeo(app, m, alArrancar = false) { pantalla = Pantalla.INICIO }
                        Pantalla.MODELO -> PantallaModelo(app.motor, m) { pantalla = Pantalla.INICIO }
                        Pantalla.INICIO -> Inicio(app, m, { pantalla = Pantalla.CHEQUEO }, { pantalla = Pantalla.MODELO })
                    }
                }
            }
        }
    }
}

/** Al arrancar pasa las comprobaciones y sigue sola si no hay fallos; después se puede volver a consultar. */
@Composable
private fun Chequeo(app: SuiteApp, modifier: Modifier, alArrancar: Boolean, seguir: () -> Unit) {
    val contexto = LocalContext.current
    val hechos = remember { mutableStateMapOf<String, Resultado>().apply { if (!alArrancar) putAll(app.autochequeo.ultimo) } }
    var vez by remember { mutableIntStateOf(if (alArrancar) 1 else 0) }
    var enMarcha by remember { mutableStateOf(alArrancar) }
    LaunchedEffect(vez) {
        if (vez == 0) return@LaunchedEffect
        enMarcha = true
        hechos.clear()
        val r = withContext(Dispatchers.IO) { app.autochequeo.ejecutar { c, x -> hechos[c.id] = x } }
        enMarcha = false
        if (alArrancar && vez == 1 && r.values.none { it.salud == Salud.FALLO }) { delay(700); seguir() }
    }
    Column(modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text("Autochequeo", style = MaterialTheme.typography.headlineLarge)
        app.autochequeo.comprobaciones.forEach { c ->
            val r = hechos[c.id]
            Column(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(c.titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    Text(
                        r?.let { if (it.reparado) "Reparado" else it.salud.etiqueta } ?: if (enMarcha) "…" else "",
                        color = when (r?.salud) {
                            Salud.FALLO -> MaterialTheme.colorScheme.error
                            Salud.AVISO -> MaterialTheme.colorScheme.tertiary
                            else -> MaterialTheme.colorScheme.primary
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (r != null) Text(r.detalle, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (enMarcha) LinearProgressIndicator(Modifier.fillMaxWidth())
        else {
            Button(onClick = seguir) { Text(if (alArrancar) "Continuar" else "Volver") }
            TextButton(onClick = { vez++ }) { Text("Comprobar otra vez") }
            TextButton(onClick = {
                contexto.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Autochequeo", app.autochequeo.texto()))
            }) { Text("Copiar el informe") }
        }
    }
}

@Composable
private fun Inicio(app: SuiteApp, modifier: Modifier, verChequeo: () -> Unit, verModelo: () -> Unit) {
    val salud = app.autochequeo.ultimo.values.map { it.salud }
    val avisos = salud.count { it != Salud.BIEN }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        modifier = modifier,
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("Suite", style = MaterialTheme.typography.headlineLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = verModelo) { Text("Modelo local") }
                    TextButton(onClick = verChequeo) { Text(if (avisos == 0) "Todo bien" else if (avisos == 1) "1 aviso" else "$avisos avisos") }
                }
            }
        }
        items(Seccion.entries, key = { it.id }) { Ficha(it) }
    }
}

@Composable
private fun Ficha(s: Seccion) {
    val contexto = LocalContext.current
    val avatar = remember(s) { contexto.avatar(s) }
    Column {
        if (avatar != null) Image(
            avatar, contentDescription = null,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(20.dp)),
        )
        Text(s.titulo, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text(s.resumen, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text("Llega en la fase ${s.fase}", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium)
    }
}

/** La imagen fija del avatar. Los estados animados llegan en la fase 1. */
private fun Context.avatar(s: Seccion): ImageBitmap? = try {
    assets.open("${s.id}/avatar.webp").use { BitmapFactory.decodeStream(it) }?.asImageBitmap()
} catch (_: IOException) {
    null
}
