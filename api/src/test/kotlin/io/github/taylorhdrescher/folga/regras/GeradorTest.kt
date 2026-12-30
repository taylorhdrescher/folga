package io.github.taylorhdrescher.folga.regras

import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class GeradorTest {

	private val gerador = Gerador()

	/** Dois turnos de abertura e dois de fechamento, com almoços desencontrados. */
	private val modelos = listOf(
		turno("07:00", "16:00", "11:00", 60),
		turno("07:00", "16:00", "12:00", 60),
		turno("13:00", "22:00", "17:00", 60),
		turno("13:00", "22:00", "18:00", 60),
	)

	/** Loja aberta das 7h às 22h, todos os dias, com uma pessoa no caixa. */
	private val umCaixaODiaTodo = demandaTodoDia(CAIXA, "07:00", "22:00", 1)

	@Test
	fun `equipe suficiente cobre a loja sem quebrar nenhuma regra`() {
		val ctx = contexto(*(1L..7L).map { pessoa(it) }.toTypedArray(), demandas = umCaixaODiaTodo)
		val r = gerador.gerar(ctx, modelos)

		assertEquals(emptyList(), r.validacao.bloqueios)
		assertEquals(100.0, r.nota.coberturaPercentual)
		assertTrue(r.diagnosticos.isEmpty())
		assertTrue(r.nota.pontos >= 80, "nota ${r.nota}")
		// Ninguém passa da carga: o gerador não planeja hora extra.
		assertEquals(0, r.nota.horasExtrasMin)
	}

	@Test
	fun `a mesma entrada gera sempre a mesma escala`() {
		val ctx = contexto(*(1L..7L).map { pessoa(it) }.toTypedArray(), demandas = umCaixaODiaTodo)
		assertEquals(gerador.gerar(ctx, modelos).alocacoes, gerador.gerar(ctx, modelos).alocacoes)
	}

	@Test
	fun `equipe pequena demais gera buraco explicado em vez de escala ilegal`() {
		val ctx = contexto(pessoa(1), pessoa(2), demandas = umCaixaODiaTodo)
		val r = gerador.gerar(ctx, modelos)

		assertEquals(emptyList(), r.validacao.bloqueios)
		assertTrue(r.nota.coberturaPercentual < 80, "cobertura ${r.nota.coberturaPercentual}")
		assertTrue(r.diagnosticos.isNotEmpty())
		assertTrue(r.diagnosticos.all { it.pessoasNaFuncao == 2 })
		assertTrue("2 pessoa(s) fazem essa função" in r.diagnosticos.first().resumo)
	}

	@Test
	fun `ninguem da equipe faz a funcao`() {
		val ctx = contexto(pessoa(1), semanas = 1, demandas = demandaTodoDia(COZINHA, "10:00", "14:00", 1))
		val r = gerador.gerar(ctx, modelos + CURTO)
		assertEquals("Ninguém da equipe faz essa função.", r.diagnosticos.first().resumo)
	}

	@Test
	fun `respeita ferias e menor de idade`() {
		val ferias = Ausencia(TipoAusencia.FERIAS, SEGUNDA, SEGUNDA.plusDays(13))
		val ctx = contexto(
			pessoa(1, ausencias = listOf(ferias)),
			pessoa(2, menor = true, carga = 30 * 60),
			*(3L..8L).map { pessoa(it) }.toTypedArray(),
			demandas = umCaixaODiaTodo,
		)
		val r = gerador.gerar(ctx, modelos)

		assertEquals(emptyList(), r.validacao.bloqueios)
		assertTrue(r.alocacoes.none { it.funcionarioId == 1L && ferias.cobre(it.data) })
		assertTrue(r.alocacoes.filter { it.funcionarioId == 2L }.all { CalculoHoras.noturnoRealMin(it.turno) == 0 })
	}

	@Test
	fun `domingos distribuidos de forma justa`() {
		val ctx = contexto(*(1L..7L).map { pessoa(it) }.toTypedArray(), demandas = umCaixaODiaTodo)
		val domingos = gerador.gerar(ctx, modelos).nota.domingosPorPessoa.values
		assertTrue(domingos.max() - domingos.min() <= 1, "domingos: $domingos")
	}

	@Test
	fun `sugere contratacao quando nao fecha`() {
		val ctx = contexto(*(1L..4L).map { pessoa(it) }.toTypedArray(), demandas = umCaixaODiaTodo)
		val r = gerador.gerar(ctx, modelos)
		val sugestao = Contratacao.sugerir(ctx, modelos, r.alocacoes, gerador).single()

		assertEquals(CAIXA, sugestao.funcaoId)
		assertTrue(sugestao.cobertoMin > 0)
		assertTrue(sugestao.turnos.isNotEmpty())
		// Salário estimado pela média do salário-hora da função.
		assertEquals(Custos.valorHoraCentavos(210_000, 40 * 60) * TabelaJornada.divisor(sugestao.cargaSemanalMin), sugestao.salarioEstimadoCentavos.toDouble(), 1.0)
	}

	@Test
	fun `pode melhorar so uma pessoa mantendo o resto fixo`() {
		val ctx = contexto(*(1L..7L).map { pessoa(it) }.toTypedArray(), demandas = umCaixaODiaTodo)
		val base = gerador.gerar(ctx, modelos)
		val outros = base.alocacoes.filter { it.funcionarioId != 7L }
		val r = gerador.gerar(ctx, modelos, iniciais = outros, livres = setOf(7L))
		assertEquals(outros.toSet(), r.alocacoes.filter { it.funcionarioId != 7L }.toSet())
	}
}
