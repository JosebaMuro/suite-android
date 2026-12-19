package app.suite.core

import kotlin.math.roundToInt

/** Una imagen en memoria y sus retoques. Cada operación devuelve otra imagen, así que deshacer es gratis. */
class Imagen(val ancho: Int, val alto: Int, val px: IntArray) {
    init { require(px.size == ancho * alto) }

    private inline fun nueva(w: Int, h: Int, f: (Int, Int) -> Int): Imagen { val r = IntArray(w * h); var i = 0; for (y in 0 until h) for (x in 0 until w) r[i++] = f(x, y); return Imagen(w, h, r) }

    fun girar() = nueva(alto, ancho) { x, y -> px[(alto - 1 - x) * ancho + y] }
    fun voltear() = nueva(ancho, alto) { x, y -> px[y * ancho + ancho - 1 - x] }

    fun recortar(x0: Int, y0: Int, w: Int, h: Int): Imagen {
        if (x0 < 0 || y0 < 0 || w < 1 || h < 1 || x0 + w > ancho || y0 + h > alto) throw ErrorHerramienta("El recorte se sale de la imagen ($ancho × $alto).")
        return nueva(w, h) { x, y -> px[(y0 + y) * ancho + x0 + x] }
    }

    /** Media de área al reducir e interpolación al ampliar. */
    fun redimensionar(w: Int, h: Int): Imagen {
        if (w !in 1..8000 || h !in 1..8000) throw ErrorHerramienta("El tamaño tiene que estar entre 1 y 8000 píxeles.")
        val fx = ancho.toFloat() / w; val fy = alto.toFloat() / h
        if (fx >= 1 && fy >= 1) return nueva(w, h) { x, y ->
            val x1 = (x * fx).toInt(); val x2 = maxOf(x1 + 1, ((x + 1) * fx).toInt()).coerceAtMost(ancho); val y1 = (y * fy).toInt(); val y2 = maxOf(y1 + 1, ((y + 1) * fy).toInt()).coerceAtMost(alto)
            var a = 0L; var r = 0L; var g = 0L; var b = 0L
            for (yy in y1 until y2) for (xx in x1 until x2) { val p = px[yy * ancho + xx]; a += p ushr 24; r += p shr 16 and 255; g += p shr 8 and 255; b += p and 255 }
            val n = (x2 - x1) * (y2 - y1)
            ((a / n).toInt() shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
        }
        return nueva(w, h) { x, y ->
            val sx = ((x + .5f) * fx - .5f).coerceIn(0f, ancho - 1f); val sy = ((y + .5f) * fy - .5f).coerceIn(0f, alto - 1f)
            val x1 = sx.toInt(); val y1 = sy.toInt(); val x2 = minOf(x1 + 1, ancho - 1); val y2 = minOf(y1 + 1, alto - 1); val dx = sx - x1; val dy = sy - y1
            var r = 0
            for (d in intArrayOf(24, 16, 8, 0)) {
                fun c(i: Int, j: Int) = (px[j * ancho + i] ushr d and 255).toFloat()
                r = r or (((c(x1, y1) * (1 - dx) + c(x2, y1) * dx) * (1 - dy) + (c(x1, y2) * (1 - dx) + c(x2, y2) * dx) * dy).roundToInt() shl d)
            }
            r
        }
    }

    private inline fun color(f: (Float, Float, Float, FloatArray) -> Unit): Imagen {
        val t = FloatArray(3)
        val r = IntArray(px.size)
        for (i in px.indices) { val p = px[i]; f((p shr 16 and 255).toFloat(), (p shr 8 and 255).toFloat(), (p and 255).toFloat(), t); r[i] = (p and -0x1000000) or (octeto(t[0]) shl 16) or (octeto(t[1]) shl 8) or octeto(t[2]) }
        return Imagen(ancho, alto, r)
    }

    private fun octeto(v: Float) = if (v <= 0f) 0 else if (v >= 255f) 255 else (v + .5f).toInt()

    /** Cada valor va de -100 a 100; 0 no cambia nada. */
    fun ajustar(brillo: Int = 0, contraste: Int = 0, saturacion: Int = 0): Imagen {
        val b = brillo * 1.5f; val k = if (contraste >= 0) 1 + contraste / 50f else 1 + contraste / 100f; val s = if (saturacion >= 0) 1 + saturacion / 50f else 1 + saturacion / 100f
        return color { r, g, a, t -> val l = .299f * r + .587f * g + .114f * a; t[0] = ((l + (r - l) * s) - 128) * k + 128 + b; t[1] = ((l + (g - l) * s) - 128) * k + 128 + b; t[2] = ((l + (a - l) * s) - 128) * k + 128 + b }
    }

    fun filtro(n: String): Imagen = when (n) {
        "grises" -> ajustar(saturacion = -100)
        "sepia" -> color { r, g, b, t -> t[0] = .393f * r + .769f * g + .189f * b; t[1] = .349f * r + .686f * g + .168f * b; t[2] = .272f * r + .534f * g + .131f * b }
        "negativo" -> color { r, g, b, t -> t[0] = 255 - r; t[1] = 255 - g; t[2] = 255 - b }
        "desenfocar" -> caja(maxOf(1, minOf(ancho, alto) / 150)).caja(maxOf(1, minOf(ancho, alto) / 150))
        "enfocar" -> { val d = caja(1); val r = IntArray(px.size); for (i in px.indices) { var v = px[i] and -0x1000000; for (s in intArrayOf(16, 8, 0)) { val c = px[i] shr s and 255; v = v or ((c + (c - (d.px[i] shr s and 255))).coerceIn(0, 255) shl s) }; r[i] = v }; Imagen(ancho, alto, r) }
        else -> throw ErrorHerramienta("Filtros: ${FILTROS.joinToString()}.")
    }

    /** Desenfoque de caja en dos pasadas con suma móvil: tarda lo mismo con cualquier radio. */
    private fun caja(r: Int): Imagen {
        fun pasada(s: IntArray, w: Int, h: Int): IntArray {
            val o = IntArray(s.size); val n = 2 * r + 1
            for (y in 0 until h) {
                var a = 0; var b = 0; var c = 0; val f = y * w
                for (k in -r..r) { val p = s[f + k.coerceIn(0, w - 1)]; a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255 }
                for (x in 0 until w) {
                    o[x * h + y] = (s[f + x] and -0x1000000) or (a / n shl 16) or (b / n shl 8) or (c / n)
                    val e = s[f + minOf(x + r + 1, w - 1)]; val q = s[f + maxOf(x - r, 0)]
                    a += (e shr 16 and 255) - (q shr 16 and 255); b += (e shr 8 and 255) - (q shr 8 and 255); c += (e and 255) - (q and 255)
                }
            }
            return o
        }
        return Imagen(ancho, alto, pasada(pasada(px, ancho, alto), alto, ancho))
    }

    /** Endereza una foto según el código de orientación EXIF, de 1 a 8. */
    fun enderezar(o: Int): Imagen = when (o) { 2 -> voltear(); 3 -> girar().girar(); 4 -> girar().girar().voltear(); 5 -> girar().voltear(); 6 -> girar(); 7 -> girar().girar().girar().voltear(); 8 -> girar().girar().girar(); else -> this }

    companion object {
        /** La orientación que la cámara apunta en un JPEG; 1 si no dice nada. */
        fun orientacion(b: ByteArray): Int {
            fun u(i: Int) = b[i].toInt() and 255
            var i = 2
            if (b.size < 4 || u(0) != 0xFF || u(1) != 0xD8) return 1
            while (i + 10 < b.size && u(i) == 0xFF) {
                val largo = u(i + 2) * 256 + u(i + 3)
                if (u(i + 1) == 0xE1 && b.copyOfRange(i + 4, i + 8).decodeToString() == "Exif") {
                    val t = i + 10
                    if (t + 8 > b.size) return 1
                    val peq = u(t) == 'I'.code
                    fun c(k: Int) = if (k + 1 >= b.size) 0 else if (peq) u(k) + u(k + 1) * 256 else u(k) * 256 + u(k + 1)
                    val d = t + if (peq) c(t + 4) else c(t + 6)
                    for (e in 0 until minOf(c(d), 64)) if (c(d + 2 + e * 12) == 0x112) return c(d + 10 + e * 12).takeIf { it in 1..8 } ?: 1
                    return 1
                }
                if (u(i + 1) == 0xDA || largo < 2) return 1
                i += 2 + largo
            }
            return 1
        }

        val FILTROS = listOf("grises", "sepia", "negativo", "enfocar", "desenfocar") }
}
