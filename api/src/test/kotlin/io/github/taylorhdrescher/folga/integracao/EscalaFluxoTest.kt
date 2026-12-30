package io.github.taylorhdrescher.folga.integracao

import io.github.taylorhdrescher.folga.ApiTeste
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EscalaFluxoTest : ApiTeste() {

	@Test
	fun `ciclo completo - gerar, conferir, quebrar regra, corrigir, publicar e versionar`() {
		val s = novaEmpresa()
		val op = montarOperacao(s, pessoas = 7)
		// Férias de uma pessoa: a escala não pode pôr turno nesses dias.
		s.post("/api/funcionarios/${op.pessoas[0]}/ausencias", """{"tipo":"FERIAS","inicio":"2027-01-12","fim":"2027-01-13"}""").esperar(201)

		val gerada = s.post("/api/escalas", """{"inicio":"2027-01-11","semanas":2}""").esperar(201)
		val id = gerada.numero("$.escala.id")
		assertEquals("RASCUNHO", gerada.texto("$.escala.status"))
		assertEquals(true, gerada.ler("$.podePublicar"))
		assertTrue(gerada.lista("$.violacoes[?(@.gravidade == 'BLOQUEIA')]").isEmpty(), gerada.corpo)
		assertTrue(gerada.numero("$.nota.pontos") > 50)
		assertEquals(14 * 1, gerada.lista("$.cobertura").size)
		val ferias = gerada.lista("$.turnos[?(@.funcionarioId == ${op.pessoas[0]} && (@.data == '2027-01-12' || @.data == '2027-01-13'))]")
		assertTrue(ferias.isEmpty(), "Escalou alguém de férias")

		// Escolhe alguém que trabalha 5 dias na primeira semana e põe um 6º turno numa folga.
		@Suppress("UNCHECKED_CAST")
		val turnos = gerada.lista("$.turnos") as List<Map<String, Any>>
		val semana1 = (11..17).map { LocalDate.of(2027, 1, it).toString() }
		val pessoa = op.pessoas.first { p -> turnos.count { (it["funcionarioId"] as Number).toLong() == p && it["data"] in semana1 } == 5 }
		val folga = semana1.first { d -> turnos.none { (it["funcionarioId"] as Number).toLong() == pessoa && it["data"] == d } }
		val sexto = """{"mudancas":[{"funcionarioId":$pessoa,"data":"$folga","turno":{"funcaoId":${op.funcao},"inicio":"07:00","fim":"16:24","intervaloInicio":"11:00","intervaloMin":60}}],"simular":%s}"""

		// Simular (arrastar e soltar): mostra o problema e não salva nada.
		val simulado = s.post("/api/escalas/$id/alteracoes", sexto.format("true")).esperar(200)
		assertTrue(simulado.lista("$.novas[?(@.regra == 'FOLGAS_SEMANAIS')]").isNotEmpty(), simulado.corpo)
		assertTrue(simulado.numero("$.bloqueiosDepois") > 0)
		assertEquals(turnos.size, s.get("/api/escalas/$id").esperar(200).lista("$.turnos").size)

		// Salvar mesmo assim: a escala fica impedida de publicar.
		val quebrada = s.post("/api/escalas/$id/alteracoes", sexto.format("false")).esperar(200)
		assertEquals(false, quebrada.ler("$.podePublicar"))
		val erro = s.post("/api/escalas/$id/publicar").esperar(422)
		assertTrue(erro.corpo.contains("lei não permite"))

		// Corrigir (tirar o turno) e publicar.
		s.post("/api/escalas/$id/alteracoes", """{"mudancas":[{"funcionarioId":$pessoa,"data":"$folga"}]}""").esperar(200)
		val publicada = s.post("/api/escalas/$id/publicar").esperar(200)
		assertEquals("PUBLICADA", publicada.texto("$.escala.status"))
		assertEquals(false, publicada.ler("$.editavel"))

		// Publicada não muda: ajuste vira uma versão nova.
		s.post("/api/escalas/$id/alteracoes", sexto.format("false")).esperar(422)
		s.delete("/api/escalas/$id").esperar(422)
		val v2 = s.post("/api/escalas/$id/nova-versao").esperar(201)
		val id2 = v2.numero("$.escala.id")
		assertEquals(2L, v2.numero("$.escala.versao"))
		assertEquals(turnos.size, v2.lista("$.turnos").size)
		s.post("/api/escalas/$id/nova-versao").esperar(422)
		s.post("/api/escalas/$id2/publicar").esperar(200)
		assertEquals("SUBSTITUIDA", s.get("/api/escalas/$id").esperar(200).texto("$.escala.status"))
		assertEquals(2, s.get("/api/escalas/$id2").esperar(200).lista("$.versoes").size)

		// Períodos vivos não se sobrepõem.
		s.post("/api/escalas", """{"inicio":"2027-01-18","semanas":1}""").esperar(422)
		// Rascunho pode ser apagado.
		val outra = s.post("/api/escalas", """{"inicio":"2027-01-25","semanas":1}""").esperar(201).numero("$.escala.id")
		s.delete("/api/escalas/$outra").esperar(204)
		s.get("/api/escalas/$outra").esperar(404)
	}

	@Test
	fun `datas inválidas e cadastro incompleto dão mensagem clara`() {
		val s = novaEmpresa()
		s.post("/api/escalas", """{"inicio":"2027-01-11","semanas":1}""").esperar(422).also { assertTrue(it.corpo.contains("Cadastre a equipe")) }
		val op = montarOperacao(s, pessoas = 3)
		s.post("/api/escalas", """{"inicio":"2027-01-12","semanas":1}""").esperar(422).also { assertTrue(it.corpo.contains("segunda"), it.corpo) }
		s.post("/api/escalas", """{"inicio":"2026-12-07","semanas":1}""").esperar(422).also { assertTrue(it.corpo.contains("já passou")) }
		s.post("/api/escalas", """{"inicio":"2027-01-11","semanas":9}""").esperar(400)
		s.post("/api/turnos", """{"nome":"Errado","inicio":"08:00","fim":"23:30","intervaloInicio":"12:00","intervaloMin":60}""").esperar(422)
		// A validação entra em cada item da lista (hora inválida, quantidade zero).
		s.put("/api/cobertura", """{"itens":[{"funcaoId":${op.funcao},"dia":"SEG","inicio":"8h","fim":"12:00","quantidade":0}]}""").esperar(400)
	}

	@Test
	fun `menor de idade não pode ficar no turno da noite`() {
		val s = novaEmpresa()
		val op = montarOperacao(s, pessoas = 5)
		val menor = s.post(
			"/api/funcionarios",
			"""{"nome":"Aprendiz","funcoes":[${op.funcao}],"cargaSemanalMin":1800,"salarioCentavos":120000,"menorDeIdade":true,"aprendiz":true}""",
		).esperar(201).numero("$.id")
		val id = s.post("/api/escalas", """{"inicio":"2027-01-11","semanas":1}""").esperar(201).numero("$.escala.id")
		val r = s.post(
			"/api/escalas/$id/alteracoes",
			"""{"simular":true,"mudancas":[{"funcionarioId":$menor,"data":"2027-01-13","turno":{"funcaoId":${op.funcao},"inicio":"17:00","fim":"23:00","intervaloInicio":"20:00","intervaloMin":15}}]}""",
		).esperar(200)
		assertTrue(r.lista("$.novas[?(@.regra == 'MENOR_NOTURNO')]").isNotEmpty(), r.corpo)
		// E aprendiz com mais de 36 h na semana nem cadastra.
		s.post(
			"/api/funcionarios",
			"""{"nome":"Aprendiz 2","funcoes":[${op.funcao}],"cargaSemanalMin":2520,"menorDeIdade":true,"aprendiz":true}""",
		).esperar(422)
	}

	@Test
	fun `licença-paternidade calcula o fim pela lei e avisa da estabilidade`() {
		val s = novaEmpresa()
		val op = montarOperacao(s, pessoas = 3)
		val r = s.post("/api/funcionarios/${op.pessoas[1]}/ausencias", """{"tipo":"LICENCA_PATERNIDADE","inicio":"2027-01-20"}""").esperar(201)
		// 2027: 10 dias (Lei 15.371/2026), contando o primeiro.
		assertEquals("2027-01-29", r.texto("$.fim"))
		assertEquals("2027-02-28", r.texto("$.estabilidadeAte"))
		val pessoa = s.get("/api/funcionarios/${op.pessoas[1]}").esperar(200)
		assertTrue(pessoa.lista("$.alertas").any { it.toString().contains("não pode ser dispensado") })
		// Sobreposição com outra ausência é recusada.
		s.post("/api/funcionarios/${op.pessoas[1]}/ausencias", """{"tipo":"ATESTADO","inicio":"2027-01-25","fim":"2027-01-26"}""").esperar(422)
	}

	@Test
	fun `custos e simulação 44 x 42 x 40 h para o dono`() {
		val s = novaEmpresa()
		val op = montarOperacao(s, pessoas = 6)
		// Um contrato antigo de 44 h aparece como acima do teto.
		s.post("/api/funcionarios", """{"nome":"Antigo","funcoes":[${op.funcao}],"cargaSemanalMin":2640,"salarioCentavos":300000}""").esperar(201)
		val id = s.post("/api/escalas", """{"inicio":"2027-01-11","semanas":2}""").esperar(201).numero("$.escala.id")
		val custos = s.get("/api/escalas/$id/custos").esperar(200)
		assertTrue(custos.numero("$.totalMensalCentavos") >= custos.numero("$.folhaMensalCentavos"))
		assertEquals(7, custos.lista("$.pessoas").size)

		val sim = s.post("/api/simulacoes/transicao", """{"inicio":"2027-01-11"}""").esperar(200)
		assertEquals(listOf(44, 42, 40), sim.lista("$.cenarios[*].regime.tetoHoras").map { (it as Number).toInt() })
		val valorHora = sim.lista("$.cenarios[*].valorHoraMedioCentavos").map { (it as Number).toLong() }
		// Mesmo salário, menos horas: a hora fica mais cara.
		assertTrue(valorHora[0] < valorHora[1] && valorHora[1] < valorHora[2], valorHora.toString())

		val painel = s.get("/api/painel").esperar(200)
		assertEquals(1, painel.lista("$.contratosAcimaHoje").size)
		assertEquals(344L, painel.numero("$.transicao.dias"))
	}
}
