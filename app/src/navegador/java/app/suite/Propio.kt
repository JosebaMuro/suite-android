package app.suite

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

class Propio : Extras() {
    override val navegador: (@Composable (String, (String, String) -> Unit, Modifier) -> Unit) = { u, f, m -> Navegador(u, f, m) }
}
