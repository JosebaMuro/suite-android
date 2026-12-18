package app.suite.core

import java.security.GeneralSecurityException
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** Copias cifradas con contraseña: PBKDF2 con 210 000 vueltas y AES-256-GCM, que además detecta cambios. */
object Copias {
    private val MARCA = "SUITE1".toByteArray()
    private fun derivar(c: String, sal: ByteArray): SecretKey = SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(c.toCharArray(), sal, 210_000, 256)).encoded, "AES")

    fun cifrar(datos: ByteArray, contrasena: String): ByteArray {
        if (contrasena.length < 8) throw ErrorHerramienta("La contraseña necesita al menos 8 caracteres.")
        val sal = ByteArray(16).also(SecureRandom()::nextBytes)
        return MARCA + sal + cerrar(datos, derivar(contrasena, sal))
    }

    fun descifrar(b: ByteArray, contrasena: String): ByteArray {
        if (b.size < 50 || !b.copyOf(6).contentEquals(MARCA)) throw ErrorHerramienta("No es una copia de la Suite.")
        return try { abrir(b.copyOfRange(22, b.size), derivar(contrasena, b.copyOfRange(6, 22))) } catch (_: GeneralSecurityException) { throw ErrorHerramienta("La contraseña no es correcta o el archivo está dañado.") }
    }

    fun cerrar(d: ByteArray, k: SecretKey): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.ENCRYPT_MODE, k); iv + doFinal(d) }
    fun abrir(b: ByteArray, k: SecretKey): ByteArray = Cipher.getInstance("AES/GCM/NoPadding").run { init(Cipher.DECRYPT_MODE, k, GCMParameterSpec(128, b, 0, 12)); doFinal(b, 12, b.size - 12) }
}
