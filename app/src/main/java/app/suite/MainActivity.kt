package app.suite

import android.content.Context
import android.graphics.BitmapFactory
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.suite.core.Seccion

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val acento = if (isSystemInDarkTheme()) darkColorScheme(primary = Color(0xFF8FCBDD)) else lightColorScheme(primary = Color(0xFF1F4E5F))
            MaterialTheme(colorScheme = acento) { Inicio() }
        }
    }
}

@Composable
private fun Inicio() {
    Scaffold { borde ->
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.padding(borde),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Text("Suite", style = MaterialTheme.typography.headlineLarge)
            }
            items(Seccion.entries, key = { it.id }) { Ficha(it) }
        }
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
} catch (_: java.io.IOException) {
    null
}
