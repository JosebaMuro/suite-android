package app.suite.motor

import android.content.Context
import app.suite.core.Acelerador
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message
import java.io.File

/** Un modelo .litertlm cargado con LiteRT-LM en un acelerador. */
class MotorLiteRt private constructor(private val engine: Engine, val archivo: String, val acelerador: Acelerador) : AutoCloseable {

    fun responder(instrucciones: String, texto: String): String {
        val partes: List<Content> = listOf(Content.Text(texto))
        return engine.createConversation(ConversationConfig(systemInstruction = Contents.of(instrucciones))).use { c ->
            c.sendMessage(Message.of(partes)).contents.contents.filterIsInstance<Content.Text>().joinToString("") { it.text }
        }
    }

    override fun close() = engine.close()

    companion object {
        fun cargar(contexto: Context, archivo: File, acelerador: Acelerador, tokens: Int): MotorLiteRt {
            val engine = Engine(
                EngineConfig(
                    modelPath = archivo.absolutePath,
                    backend = when (acelerador) {
                        Acelerador.NPU -> Backend.NPU(contexto.applicationInfo.nativeLibraryDir)
                        Acelerador.GPU -> Backend.GPU()
                        Acelerador.CPU -> Backend.CPU()
                    },
                    maxNumTokens = tokens,
                    cacheDir = contexto.cacheDir.absolutePath,
                )
            )
            try {
                engine.initialize()
            } catch (t: Throwable) {
                // Sin iniciar, close() también falla y taparía el motivo de verdad
                runCatching { engine.close() }
                throw t
            }
            return MotorLiteRt(engine, archivo.name, acelerador)
        }
    }
}
