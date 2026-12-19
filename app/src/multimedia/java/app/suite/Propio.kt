package app.suite

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import app.suite.core.ErrorHerramienta
import app.suite.core.Medios
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class Propio : Extras() { override fun medios(app: SuiteApp): Medios = MediosAndroid(app) }

/** Audio y vídeo con Media3, que usa los codificadores del propio móvil. */
@OptIn(UnstableApi::class)
class MediosAndroid(private val c: Context) : Medios {
    private fun exportar(comp: Composition, destino: File) {
        val fin = CountDownLatch(1)
        var error: ExportException? = null
        var t: Transformer? = null
        val h = Handler(Looper.getMainLooper())
        h.post {
            t = Transformer.Builder(c).addListener(object : Transformer.Listener {
                override fun onCompleted(x: Composition, r: ExportResult) = fin.countDown()
                override fun onError(x: Composition, r: ExportResult, e: ExportException) { error = e; fin.countDown() }
            }).build().also { it.start(comp, destino.path) }
        }
        if (!fin.await(1, TimeUnit.HOURS)) { h.post { t?.cancel() }; destino.delete(); throw ErrorHerramienta("Ha tardado demasiado.") }
        error?.let { destino.delete(); throw ErrorHerramienta(when (it.errorCode) {
            ExportException.ERROR_CODE_MUXING_TIMEOUT -> "Ese tramo no tiene imágenes suficientes. Prueba con otros segundos."
            ExportException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED, ExportException.ERROR_CODE_IO_UNSPECIFIED -> "Este móvil no puede leer ese archivo."
            else -> "No se ha podido editar: ${it.errorCodeName}."
        }) }
    }
    private fun pieza(f: File, conf: MediaItem.Builder.() -> Unit = {}) = EditedMediaItem.Builder(MediaItem.Builder().setUri(Uri.fromFile(f)).apply(conf).build())
    private fun una(e: EditedMediaItem) = Composition.Builder(EditedMediaItemSequence.Builder(e).build()).build()

    override fun recortar(f: File, desde: Double, hasta: Double, destino: File) = exportar(una(pieza(f) { setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs((desde * 1000).toLong()).setEndPositionMs((hasta * 1000).toLong()).build()) }.build()), destino)
    override fun extraerAudio(f: File, destino: File) = exportar(una(pieza(f).setRemoveVideo(true).build()), destino)
    override fun quitarAudio(f: File, destino: File) = exportar(una(pieza(f).setRemoveAudio(true).build()), destino)
    override fun unir(fs: List<File>, destino: File) = exportar(Composition.Builder(EditedMediaItemSequence.Builder(fs.map { pieza(it).build() }).build()).build(), destino)
}
