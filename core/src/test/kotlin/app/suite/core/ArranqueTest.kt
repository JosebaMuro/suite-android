package app.suite.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ArranqueTest {
    private val m = "gemma.litertlm"
    private val gpu = EstadoMotor.clave(m, Acelerador.GPU)
    private val cpu = EstadoMotor.clave(m, Acelerador.CPU)
    private val base = EstadoMotor(version = "1")
    private fun arranque(e: EstadoMotor, c: Cierre = Cierre.NORMAL, v: String = "1") = Autoajuste.alArrancar(e, v, c)

    @Test fun recomiendaLoQueCabe() {
        assertNull(Modelos.recomendado(3.5))
        assertEquals("gemma-4-e2b", Modelos.recomendado(7.4)?.id)
        assertEquals("gemma-4-e4b", Modelos.recomendado(11.3)?.id)
    }

    @Test fun conDatosMovilesSePreguntaYConWifiNo() {
        val m = Modelos.catalogo.first()
        assertNull(Modelos.avisoDatos(m, dePago = false))
        val t = Modelos.avisoDatos(m, dePago = true)!!
        assertTrue("2,5 GB" in t && "tarifa de datos" in t, t)
    }

    @Test fun laNpuSoloConModelosDeEseChip() {
        assertEquals(listOf(Acelerador.GPU, Acelerador.CPU), Modelos.orden("gemma-4-E2B-it.litertlm", "Tensor G5"))
        assertEquals(Acelerador.NPU, Modelos.orden("gemma-4-E2B-it_Google_Tensor_G5.litertlm", "Tensor G5").first())
        assertEquals(Acelerador.GPU, Modelos.orden("gemma-4-E2B-it_Google_Tensor_G5.litertlm", "SM8750").first())
        assertEquals(Acelerador.GPU, Modelos.orden("x.litertlm", "").first())
    }

    @Test fun siLaGpuSeCaeAlCargarNoSeRepite() {
        val r = arranque(base.copy(enCurso = gpu), Cierre.CAIDA)
        assertEquals(listOf(Acelerador.CPU), r.estado.utilizables(m, ""))
        assertNull(r.estado.enCurso)
        assertEquals(listOf(Acelerador.GPU, Acelerador.CPU), arranque(r.estado, v = "2").estado.utilizables(m, ""))
    }

    @Test fun cerrarLaAppNoCuentaComoFallo() {
        assertTrue(arranque(base.copy(enCurso = gpu), Cierre.NORMAL).estado.rotos.isEmpty())
    }

    @Test fun laCpuNuncaSeDescarta() {
        assertTrue(Acelerador.CPU in arranque(base.copy(enCurso = cpu), Cierre.CAIDA).estado.utilizables(m, ""))
    }

    @Test fun sinMemoriaBajaElContextoYLuegoLoRecupera() {
        val r = arranque(base.copy(enCurso = EstadoMotor.GENERANDO), Cierre.MEMORIA).estado
        assertEquals(2048, r.contexto)
        assertTrue(r.rotos.isEmpty())
        assertEquals(2048, arranque(r.copy(enCurso = EstadoMotor.GENERANDO), Cierre.MEMORIA).estado.contexto)
        assertEquals(4096, arranque(r.copy(respuestas = 3)).estado.contexto)
    }

    @Test fun siYaNoSePuedeReducirSeDescartaLaGpu() {
        assertTrue(gpu in arranque(base.copy(contexto = 2048, enCurso = gpu), Cierre.MEMORIA).estado.rotos)
    }

    @Test fun conMedidasMandaLaMasRapidaYAvisaSiVaLento() {
        var e = base
        repeat(3) { e = e.conMedida(m, Acelerador.GPU, 2.0).conMedida(m, Acelerador.CPU, 3.0) }
        assertEquals(Acelerador.CPU, e.utilizables(m, "").first())
        assertTrue(arranque(e).motivos.any { "pequeño" in it })
    }

    @Test fun elEstadoSobreviveADiscoYSiEstaDanadoAvisa() {
        val e = base.copy(enCurso = gpu, rotos = setOf(cpu)).conMedida(m, Acelerador.GPU, 7.5)
        assertEquals(e, EstadoMotor.de(e.json().toString()))
        assertEquals(base, EstadoMotor.de(base.json().toString()))
        assertFails { EstadoMotor.de("{\"version\":") }
    }

    @Test fun reparaUnaVezYVuelveAComprobar() {
        var roto = true
        var arreglos = 0
        val a = Autochequeo(listOf(
            Comprobacion("a", "A", reparar = { arreglos++; roto = false }) { Resultado(if (roto) Salud.FALLO else Salud.BIEN, "x") },
            Comprobacion("b", "B", reparar = { arreglos++ }) { Resultado(Salud.FALLO, "y") },
            Comprobacion("c", "C") { error("se rompe") },
        ))
        val r = a.ejecutar()
        assertEquals(2, arreglos)
        assertTrue(r["a"]!!.reparado && r["a"]!!.salud == Salud.BIEN)
        assertFalse(r["b"]!!.reparado)
        assertEquals("se rompe", r["c"]!!.detalle)
        assertTrue("[Bien] A: x (reparado)" in a.texto())
    }

    @Test fun unaComprobacionColgadaNoBloqueaElArranque() {
        val r = Autochequeo(listOf(Comprobacion("a", "A", plazoMs = 100) { Thread.sleep(60_000); Resultado(Salud.BIEN, "") },
            Comprobacion("b", "B") { Resultado(Salud.BIEN, "") })).ejecutar()
        assertEquals(Salud.FALLO, r["a"]!!.salud)
        assertEquals(Salud.BIEN, r["b"]!!.salud)
    }

    @Test fun elServidorSeCompruebaSolo() = assertEquals(Salud.BIEN, Autochequeo.probarServidor("1").salud)

    @Test fun huella() {
        val f = File.createTempFile("huella", "").apply { writeText("abc"); deleteOnExit() }
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", Modelos.sha256(f))
    }
}
