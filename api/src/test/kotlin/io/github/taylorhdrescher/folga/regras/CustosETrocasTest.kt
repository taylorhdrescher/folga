package io.github.taylorhdrescher.folga.regras

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CustosETrocasTest {

	@Nested
	inner class Dinheiro {
		@Test
		fun `a hora fica mais cara quando o teto cai e o salario nao`() {
			// Exemplo das reportagens: R$ 2.000 → R$ 9,09 (220), R$ 9,52 (210), R$ 10,00 (200).
			assertEquals(909, Custos.valorHoraCentavos(200_000, 44 * 60).toLong())
			assertEquals(952, Custos.valorHoraCentavos(200_000, 42 * 60).toLong())
			assertEquals(1000, Custos.valorHoraCentavos(200_000, 40 * 60).toLong())
			// Hora extra (+50%): R$ 13,64 → R$ 14,29.
			assertEquals(1364, Math.round(Custos.valorHoraCentavos(200_000, 44 * 60) * 1.5))
			assertEquals(1429, Math.round(Custos.valorHoraCentavos(200_000, 42 * 60) * 1.5))
		}

		@Test
		fun `contrato de 44 horas paga a hora pelo divisor 210 depois da virada`() {
			val ctx = contexto(pessoa(1, carga = 44 * 60, salario = 200_000), semanas = 4)
			val p = Custos.calcular(cincoPorDois(1), ctx).pessoas.single()
			assertEquals(210, p.divisor)
			assertEquals(952, p.valorHoraCentavos)
		}

		@Test
		fun `escala sem extra nem noite custa so a folha`() {
			val ctx = contexto(pessoa(1, salario = 200_000))
			val r = Custos.calcular(cincoPorDois(1), ctx)
			assertEquals(200_000, r.folhaMensalCentavos)
			assertEquals(0, r.adicionaisMensaisCentavos)
		}

		@Test
		fun `hora extra, noite e feriado entram como adicionais`() {
			val quarta = SEGUNDA.plusDays(2)
			val ctx = contexto(pessoa(1, salario = 200_000, carga = 40 * 60), semanas = 1, feriados = mapOf(quarta to "Feriado"))
			val noite = turno("14:00", "23:00", "18:00", 60)
			val p = Custos.calcular(cincoPorDois(1, semanas = 1, t = noite), ctx).pessoas.single()
			// 1 h por noite (22h às 23h) conta 1h08 pela hora reduzida: 5h40 na semana.
			assertEquals(5 * 68, p.noturnoMin)
			assertEquals(5 * 8, p.extraMin)
			assertTrue(p.feriadoMin > 0)
			assertTrue(p.noturnoCentavos > 0 && p.extraCentavos > 0 && p.feriadoCentavos > 0)
		}
	}

	@Nested
	inner class TrocaDeFolga {
		private val sabado = SEGUNDA.plusDays(5)
		private val domingo = SEGUNDA.plusDays(6)

		@Test
		fun `troco meu sabado pelo seu domingo`() {
			// Pessoa 1 trabalha seg a sáb (folga dom e qui); pessoa 2 trabalha ter a dom (folga seg e sáb).
			val um = listOf(0L, 1L, 2L, 4L, 5L).map { aloca(1, SEGUNDA.plusDays(it)) }
			val dois = listOf(1L, 2L, 3L, 4L, 6L).map { aloca(2, SEGUNDA.plusDays(it)) }
			val ctx = contexto(pessoa(1), pessoa(2), semanas = 1)

			val a = Trocas.analisar(um + dois, ctx, 1, 2, listOf(sabado, domingo))
			assertTrue(a.possivel, a.problemas.toString())
			assertTrue(a.alocacoes.any { it.funcionarioId == 2L && it.data == sabado })
			assertTrue(a.alocacoes.any { it.funcionarioId == 1L && it.data == domingo })
			assertFalse(a.alocacoes.any { it.funcionarioId == 1L && it.data == sabado })
		}

		@Test
		fun `troca que deixa alguem com sete dias seguidos e recusada`() {
			val ctx = contexto(pessoa(1), pessoa(2), semanas = 2)
			// Pessoa 1 trabalha de quarta 06/01 a domingo 10/01, folga na segunda 11/01 e volta de terça a quinta.
			val um = (2L..6L).map { aloca(1, SEGUNDA.plusDays(it)) } + listOf(8L, 9L, 10L).map { aloca(1, SEGUNDA.plusDays(it)) }
			// Pessoa 2 trabalha a segunda 11/01. Se a pessoa 1 pegar esse turno, emenda 9 dias seguidos.
			val dois = listOf(aloca(2, SEGUNDA.plusDays(7)))
			val a = Trocas.analisar(um + dois, ctx, 1, 2, listOf(SEGUNDA.plusDays(7)))
			assertFalse(a.possivel)
			assertEquals(CodigoRegra.DIAS_SEGUIDOS, a.problemas.first().regra)
		}

		@Test
		fun `troca sem turno em nenhum dos dias nao faz sentido`() {
			val ctx = contexto(pessoa(1), pessoa(2), semanas = 1)
			assertThrows<IllegalArgumentException> { Trocas.analisar(emptyList(), ctx, 1, 2, listOf(sabado)) }
		}
	}
}
