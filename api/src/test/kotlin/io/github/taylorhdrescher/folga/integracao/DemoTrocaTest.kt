package io.github.taylorhdrescher.folga.integracao

import io.github.taylorhdrescher.folga.ApiTeste
import io.github.taylorhdrescher.folga.demo.DemoService
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class DemoTrocaTest : ApiTeste() {

	@Autowired
	private lateinit var demo: DemoService

	@Test
	fun `a demo chega pronta - escala publicada, painel com avisos e link do funcionário`() {
		val (s, r) = entrarNaDemo()
		assertEquals("Padaria Trigo Bom", r.texto("$.eu.empresa.nome"))
		assertEquals(true, r.ler("$.eu.empresa.demo"))
		assertEquals("DONO", r.texto("$.eu.usuario.papel"))

		val painel = s.get("/api/painel").esperar(200)
		assertEquals(14L, painel.numero("$.equipeAtiva"))
		assertEquals(2, painel.lista("$.contratosAcimaHoje").size) // Fábio e Marta ainda em 44 h
		assertNotNull(painel.ler<Any?>("$.escalaAtual.id"))
		assertEquals(1L, painel.numero("$.trocasParaDecidir"))

		val escala = s.get("/api/escalas/${painel.numero("$.escalaAtual.id")}").esperar(200)
		assertTrue(escala.lista("$.violacoes[?(@.gravidade == 'BLOQUEIA')]").isEmpty())
		assertTrue((escala.ler<Number>("$.nota.coberturaPercentual")).toDouble() > 85.0, escala.texto("$.nota"))
		// O aprendiz menor de idade nunca passa de 6 h nem entra na noite.
		val aprendiz = (escala.lista("\$.pessoas[?(@.aprendiz == true)].id").single() as Number).toLong()
		val turnosAprendiz = escala.lista("$.turnos[?(@.funcionarioId == $aprendiz)].trabalhadoMin").map { (it as Number).toInt() }
		assertTrue(turnosAprendiz.all { it <= 360 }, turnosAprendiz.toString())

		// Portal do funcionário (sem login): a própria escala, sem dados de salário.
		val link = r.texto("$.linkFuncionario").removePrefix("/f/")
		val portal = anonimo().get("/api/publico/f/$link").esperar(200)
		assertTrue(portal.lista("$.dias").size >= 28)
		assertTrue(!portal.corpo.contains("salario"))
		val ics = anonimo().get("/api/publico/f/$link/agenda.ics").esperar(200).corpo
		assertTrue(ics.startsWith("BEGIN:VCALENDAR") && ics.contains("BEGIN:VEVENT") && ics.contains("TZID=America/Sao_Paulo"))
	}

	@Test
	fun `troca - o colega aceita no link, a gerência aprova e sai uma versão nova publicada`() {
		val (s, r) = entrarNaDemo()
		val link = r.texto("$.linkFuncionario").removePrefix("/f/")
		val portal = anonimo().get("/api/publico/f/$link").esperar(200)
		val pedido = (portal.lista("\$.trocas[?(@.status == 'PENDENTE_COLEGA')].id").first() as Number).toLong()

		// O colega aceita pelo celular...
		anonimo().post("/api/publico/f/$link/trocas/$pedido/aceitar").esperar(200).also { assertEquals("PENDENTE_GERENTE", it.texto("$.status")) }
		anonimo().post("/api/publico/f/$link/trocas/$pedido/aceitar").esperar(422)

		// ...e a gerência aprova: nova versão publicada, a anterior vira histórico.
		val antes = s.get("/api/painel").esperar(200).numero("$.escalaAtual.id")
		val aprovada = s.post("/api/trocas/$pedido/aprovar").esperar(200)
		assertEquals("APROVADA", aprovada.texto("$.status"))
		val nova = aprovada.numero("$.escalaNovaId")
		val detalhe = s.get("/api/escalas/$nova").esperar(200)
		assertEquals("PUBLICADA", detalhe.texto("$.escala.status"))
		assertTrue(detalhe.texto("$.escala.motivo").startsWith("Troca entre"))
		assertEquals("SUBSTITUIDA", s.get("/api/escalas/$antes").esperar(200).texto("$.escala.status"))
		// Depois de aprovada, o antes/depois vem das duas versões guardadas: o turno mudou de dono.
		val historico = s.get("/api/trocas?status=APROVADA").esperar(200)
		val donoAntes = historico.lista("\$[0].antes[*].funcionarioId")
		val donoDepois = historico.lista("\$[0].depois[*].funcionarioId")
		assertTrue(donoAntes.isNotEmpty() && donoDepois.isNotEmpty() && donoAntes != donoDepois, historico.corpo)
		s.post("/api/trocas/$pedido/aprovar").esperar(422)

		// A outra troca (já aceita pelo colega na demo) pode ser recusada com motivo.
		val outra = s.get("/api/trocas?status=PENDENTE_GERENTE").esperar(200).numero("$[0].id")
		s.post("/api/trocas/$outra/recusar", """{"motivo":"Dia de inventário"}""").esperar(200).also {
			assertEquals("RECUSADA", it.texto("$.status"))
			assertEquals("Dia de inventário", it.texto("$.motivoRecusa"))
		}
	}

	@Test
	fun `pedido de troca que quebra regra ou é consigo mesmo é recusado`() {
		val (_, r) = entrarNaDemo()
		val link = r.texto("$.linkFuncionario").removePrefix("/f/")
		val portal = anonimo().get("/api/publico/f/$link").esperar(200)
		val eu = portal.numero("$.trocas[0].colega.id")
		@Suppress("UNCHECKED_CAST")
		val dias = portal.lista("\$.dias") as List<Map<String, Any?>>
		val ocupados = portal.lista("\$.trocas[*].datas[*]").map { it.toString() }.toSet()
		val dia = dias.first { it["turno"] != null && it["data"].toString() > "2027-01-08" && it["data"].toString() !in ocupados }["data"]
		anonimo().post("/api/publico/f/$link/trocas", """{"colegaId":$eu,"datas":["$dia"]}""").esperar(422)
		anonimo().post("/api/publico/f/$link/trocas", """{"colegaId":$eu,"datas":["2027-01-01"]}""").esperar(422)
		anonimo().post("/api/publico/f/$link/trocas", """{"colegaId":999999,"datas":["$dia"]}""").esperar(404)
	}

	@Test
	fun `demo como gerente e limpeza depois de 48 h`() {
		val (s, r) = entrarNaDemo("GERENTE")
		assertEquals("GERENTE", r.texto("$.eu.usuario.papel"))
		val id = s.get("/api/painel").esperar(200).numero("$.escalaAtual.id")
		s.get("/api/escalas/$id/custos").esperar(403)

		relogio.adiantar(Duration.ofHours(49))
		assertTrue(demo.limpar() >= 1)
		s.get("/api/escalas/$id").esperar(404)
	}
}
