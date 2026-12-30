package io.github.taylorhdrescher.folga.integracao

import io.github.taylorhdrescher.folga.ApiTeste
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SegurancaTest : ApiTeste() {

	@Test
	fun `sem login, a API responde 401 e não mostra nada`() {
		val a = anonimo()
		for (caminho in listOf("/api/painel", "/api/funcionarios", "/api/escalas", "/api/trocas", "/api/auth/eu")) {
			a.get(caminho).esperar(401)
		}
	}

	@Test
	fun `pedido que muda dado sem o token CSRF é recusado`() {
		val s = novaEmpresa()
		val r = mvc.perform(
			MockMvcRequestBuilders.post("/api/funcoes").session(s.sessao!!).contentType(MediaType.APPLICATION_JSON).content("""{"nome":"Caixa"}"""),
		).andReturn()
		assertEquals(403, r.response.status)
		s.get("/api/funcoes").esperar(200).also { assertTrue(it.lista("$").isEmpty()) }
	}

	@Test
	fun `senha errada dá 401 e o sétimo login no mesmo minuto dá 429`() {
		val email = "ninguem@teste.local"
		repeat(6) { assertEquals(401, login(email, "senha-errada-123").second) }
		assertEquals(429, login(email, "senha-errada-123").second)
	}

	@Test
	fun `uma empresa não enxerga nem mexe nos dados da outra`() {
		val a = novaEmpresa("Empresa A")
		val opA = montarOperacao(a, pessoas = 5)
		val escalaA = a.post("/api/escalas", """{"inicio":"2027-01-11","semanas":1}""").esperar(201).numero("$.escala.id")

		val b = novaEmpresa("Empresa B")
		// Ler: o recurso "não existe" para a outra empresa (404, não 403: nem confirma que existe).
		b.get("/api/escalas/$escalaA").esperar(404)
		b.get("/api/funcionarios/${opA.pessoas[0]}").esperar(404)
		b.get("/api/escalas").esperar(200).also { assertTrue(it.lista("$").isEmpty()) }
		// Mexer.
		b.put("/api/funcionarios/${opA.pessoas[0]}", """{"nome":"Invasor","funcoes":[${opA.funcao}],"cargaSemanalMin":2520}""").esperar(404)
		b.put("/api/funcoes/${opA.funcao}", """{"nome":"Invasor","cor":"#000000"}""").esperar(404)
		b.delete("/api/escalas/$escalaA").esperar(404)
		b.post("/api/escalas/$escalaA/publicar").esperar(404)
		b.post("/api/funcionarios/${opA.pessoas[0]}/link").esperar(404)
		// Usar a função da outra empresa na própria cobertura também não vale.
		b.put("/api/cobertura", """{"itens":[{"funcaoId":${opA.funcao},"dia":"SEG","inicio":"08:00","fim":"12:00","quantidade":1}]}""").esperar(404)
		// Nada mudou do lado A.
		assertEquals("Pessoa 1", a.get("/api/funcionarios/${opA.pessoas[0]}").esperar(200).texto("$.nome"))
		a.get("/api/escalas/$escalaA").esperar(200)
	}

	@Test
	fun `gerente monta escala mas não vê salário, custos nem contas`() {
		val dono = novaEmpresa()
		val op = montarOperacao(dono, pessoas = 5)
		val g = gerente(dono)

		val pessoa = g.get("/api/funcionarios/${op.pessoas[0]}").esperar(200)
		assertNull(pessoa.ler<Any?>("$.salarioCentavos"))
		assertNull(pessoa.ler<Any?>("$.valorHoraCentavos"))
		assertFalse(g.get("/api/funcionarios").corpo.contains("salarioCentavos\":2"))

		// Pode trabalhar na escala...
		val escala = g.post("/api/escalas", """{"inicio":"2027-01-11","semanas":1}""").esperar(201).numero("$.escala.id")
		// ...mas não vê dinheiro nem gerencia contas.
		g.get("/api/escalas/$escala/custos").esperar(403)
		g.post("/api/simulacoes/transicao", "{}").esperar(403)
		g.get("/api/usuarios").esperar(403)
		g.put(
			"/api/empresa",
			"""{"nome":"X","cidade":"X","uf":"SP","comercio":true,"acordoCompensacao":false,"convencaoPermiteFeriado":false,"abreEmFeriados":true,"empresaCidada":false}""",
		).esperar(403)
		// Tentar gravar salário é recusado; editar sem salário mantém o valor que o dono pôs.
		g.put("/api/funcionarios/${op.pessoas[0]}", """{"nome":"Pessoa 1","funcoes":[${op.funcao}],"cargaSemanalMin":2520,"salarioCentavos":1}""").esperar(403)
		g.put("/api/funcionarios/${op.pessoas[0]}", """{"nome":"Pessoa Um","funcoes":[${op.funcao}],"cargaSemanalMin":2520}""").esperar(200)
		assertEquals(201_000L, dono.get("/api/funcionarios/${op.pessoas[0]}").esperar(200).numero("$.salarioCentavos"))
		dono.get("/api/escalas/$escala/custos").esperar(200)
	}

	@Test
	fun `gerente desativado não entra mais`() {
		val dono = novaEmpresa()
		val email = "gerente-sai-${System.nanoTime()}@teste.local"
		val id = dono.post("/api/usuarios", """{"nome":"Gerente","email":"$email","senha":"$SENHA"}""").esperar(201).numero("$.id")
		assertEquals(204, login(email, SENHA).second)
		dono.post("/api/usuarios/$id/desativar").esperar(200)
		assertEquals(401, login(email, SENHA).second)
	}

	@Test
	fun `link do funcionário inválido, trocado ou de pessoa desligada não abre`() {
		val dono = novaEmpresa()
		val op = montarOperacao(dono, pessoas = 3)
		anonimo().get("/api/publico/f/curto").esperar(404)
		anonimo().get("/api/publico/f/" + "a".repeat(43)).esperar(404)

		val link1 = dono.post("/api/funcionarios/${op.pessoas[0]}/link").esperar(200).texto("$.link")
		val token1 = link1.removePrefix("/f/")
		anonimo().get("/api/publico/f/$token1").esperar(200)
		// Gerar outro cancela o primeiro.
		val token2 = dono.post("/api/funcionarios/${op.pessoas[0]}/link").esperar(200).texto("$.link").removePrefix("/f/")
		anonimo().get("/api/publico/f/$token1").esperar(404)
		anonimo().get("/api/publico/f/$token2").esperar(200).also { assertFalse(it.corpo.contains("salario")) }
		// Desligado perde o acesso na hora.
		dono.post("/api/funcionarios/${op.pessoas[0]}/desativar").esperar(200)
		anonimo().get("/api/publico/f/$token2").esperar(404)
	}

	@Test
	fun `cabeçalhos de segurança e erro sem detalhes internos`() {
		val r = mvc.perform(MockMvcRequestBuilders.get("/api/painel")).andReturn()
		assertEquals("nosniff", r.response.getHeader("X-Content-Type-Options"))
		val s = novaEmpresa()
		val erro = s.post("/api/funcoes", """{"nome":""" + "\"\"" + "}").esperar(400)
		assertFalse(erro.corpo.contains("Exception"))
		assertTrue(erro.corpo.contains("erros"))
	}
}
