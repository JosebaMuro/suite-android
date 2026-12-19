package app.suite

import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.suite.core.Modelos
import app.suite.motor.GestorMotor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun PanelModelo(motor: GestorMotor) {
    val contexto = LocalContext.current
    val ambito = rememberCoroutineScope()
    var modelo by remember { mutableStateOf(motor.modelo) }
    var progreso by remember { mutableStateOf(motor.progreso) }
    var ocupado by remember { mutableStateOf<String?>(null) }
    var mensaje by rememberSaveable { mutableStateOf("") }
    var pregunta by rememberSaveable { mutableStateOf("") }
    var quitando by remember { mutableStateOf(false) }
    var espera by remember { mutableStateOf(false) }
    var conDatos by remember { mutableStateOf<app.suite.core.ModeloLocal?>(null) }

    fun hacer(que: String, tarea: () -> String) {
        ocupado = que
        mensaje = ""
        ambito.launch {
            mensaje = withContext(Dispatchers.IO) {
                try { tarea() } catch (e: Exception) { e.message ?: "Ha fallado" }
            }
            ocupado = null
            modelo = motor.modelo
            progreso = motor.progreso
        }
    }

    // Sigue la descarga, que la lleva el sistema.
    LaunchedEffect(progreso != null) {
        while (progreso != null) {
            delay(1_000)
            espera = withContext(Dispatchers.IO) { motor.esperandoWifi }
            progreso = withContext(Dispatchers.IO) { motor.progreso }
        }
        espera = false
        modelo = withContext(Dispatchers.IO) { motor.modelo }
    }

    val elegir = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) hacer("Copiando el modelo…") {
            val nombre = contexto.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "modelo.litertlm"
            motor.importar(nombre, checkNotNull(contexto.contentResolver.openInputStream(uri)) { "No se puede abrir el archivo" })
            "Modelo listo"
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("La IA funciona dentro del móvil: lo que escribas no sale de él.", style = MaterialTheme.typography.bodyLarge)

        val m = modelo
        val p = progreso
        when {
            p != null -> {
                if (espera) Text("En espera: empezará cuando haya una wifi sin límite. Puedes salir de la app.")
                else Text("Descargando, ${(p * 100).toInt()} %. Puedes salir de la app.")
                LinearProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                if (espera) Button(onClick = { conDatos = motor.enDescarga }, enabled = ocupado == null) { Text("Descargar ahora con datos móviles") }
                OutlinedButton(onClick = { hacer("Cancelando…") { motor.quitar(); "" } }) { Text("Cancelar la descarga") }
            }
            m == null -> {
                val recomendado = remember { Modelos.recomendado(motor.movil.ramGb) }
                if (recomendado == null) Text("Este móvil tiene poca memoria para estos modelos. Puedes importar uno más pequeño.")
                Modelos.catalogo.forEach { x ->
                    Column {
                        Text(x.nombre, style = MaterialTheme.typography.titleMedium)
                        Text(x.detalle + if (x == recomendado) ". Recomendado para este móvil" else "")
                        val etiqueta = "Descargar (%.1f GB)".format(x.bytes / 1e9)
                        // Con wifi se descarga sin más; con datos móviles se pregunta antes, porque son varios GB.
                        val bajar: () -> Unit = { if (motor.dePago) { conDatos = x } else { hacer("Preparando la descarga…") { motor.descargar(x, false); "" } } }
                        if (x == recomendado) Button(onClick = bajar, enabled = ocupado == null) { Text(etiqueta) }
                        else OutlinedButton(onClick = bajar, enabled = ocupado == null) { Text(etiqueta) }
                    }
                }
                OutlinedButton(onClick = { elegir.launch(arrayOf("*/*")) }, enabled = ocupado == null) { Text("Importar un archivo .litertlm") }
            }
            else -> {
                Text(motor.nombre(m), style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(pregunta, { pregunta = it }, Modifier.fillMaxWidth(), label = { Text("Pregunta de prueba") })
                Button(
                    onClick = {
                        hacer("Pensando… La primera vez tarda más, porque carga el modelo.") {
                            val r = motor.responder("Eres el asistente de una suite de oficina. Responde en español y con brevedad.", pregunta)
                            "${r.texto}\n\n${r.acelerador.etiqueta}, ${"%.1f".format(r.segundos)} s"
                        }
                    },
                    enabled = ocupado == null && pregunta.isNotBlank(),
                ) { Text("Preguntar") }
                OutlinedButton(onClick = { hacer("Midiendo… Puede tardar unos minutos.") { motor.medir { ocupado = it } } }, enabled = ocupado == null) { Text("Medir la velocidad") }
                TextButton(onClick = { quitando = true }, enabled = ocupado == null) { Text("Quitar el modelo") }
            }
        }
        ocupado?.let {
            Text(it)
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        if (mensaje.isNotEmpty()) SelectionContainer { Text(mensaje) }
    }

    conDatos?.let { x ->
        AlertDialog(
            onDismissRequest = { conDatos = null },
            title = { Text("¿Descargar con datos móviles?") },
            text = { Text(Modelos.avisoDatos(x, true).orEmpty()) },
            confirmButton = { TextButton(onClick = { conDatos = null; hacer("Preparando la descarga…") { motor.descargar(x, true); "" } }) { Text("Descargar ya") } },
            dismissButton = { TextButton(onClick = { conDatos = null; if (!espera) hacer("Preparando la descarga…") { motor.descargar(x, false); "" } }) { Text("Esperar a la wifi") } },
        )
    }

    if (quitando) AlertDialog(
        onDismissRequest = { quitando = false },
        title = { Text("¿Quitar el modelo?") },
        text = { Text("Se borrará del móvil. Para volver a usarlo habrá que descargarlo o importarlo otra vez.") },
        confirmButton = { TextButton(onClick = { quitando = false; hacer("Quitando…") { motor.quitar(); "" } }) { Text("Quitar") } },
        dismissButton = { TextButton(onClick = { quitando = false }) { Text("Cancelar") } },
    )
}
