package io.github.taylorhdrescher.folga.regras

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Cada regra da seção 4 da proposta, com o caso que passa e o que quebra.
 * 04/01/2027 (SEGUNDA) é segunda-feira, no regime de 42 h e 2 folgas.
 */
class RegrasTest {

	private val validador = Validador()
	private fun dia(n: Long): LocalDate = SEGUNDA.plusDays(n)

	@Test
	fun `5x2 de 40 horas de segunda a sexta passa limpa`() {
		val ctx = contexto(pessoa(1))
		assertEquals(emptyList(), validador.codigos(cincoPorDois(1), ctx))
	}

	@Nested
	inner class Folgas {
		@Test
		fun `seis dias na semana quebram as duas folgas`() {
			val ctx = contexto(pessoa(1), semanas = 1)
			val seis = (0L..5L).map { aloca(1, dia(it)) }
			assertTrue(CodigoRegra.FOLGAS_SEMANAIS in validador.codigos(seis, ctx))
		}

		@Test
		fun `no regime antigo de 44 horas uma folga bastava`() {
			val ctx = contexto(pessoa(1, carga = 44 * 60), semanas = 1, inicio = LocalDate.of(2026, 11, 2))
			val seis = (0L..5L).map { aloca(1, LocalDate.of(2026, 11, 2).plusDays(it), turno("08:00", "15:20", "12:00", 60)) }
			assertFalse(CodigoRegra.FOLGAS_SEMANAIS in validador.codigos(seis, ctx))
		}

		@Test
		fun `sete dias seguidos mesmo com duas folgas em cada semana`() {
			val ctx = contexto(pessoa(1), semanas = 2)
			// Semana 1: folga seg e ter, trabalha qua a dom. Semana 2: trabalha seg e ter.
			val turnos = (2L..8L).map { aloca(1, dia(it)) }
			val codigos = validador.codigos(turnos, ctx)
			assertTrue(CodigoRegra.DIAS_SEGUIDOS in codigos)
			assertFalse(CodigoRegra.FOLGAS_SEMANAIS in codigos)
		}

		@Test
		fun `historico da escala anterior conta para os dias seguidos`() {
			// Trabalhou de terça (29/12) a domingo (03/01): a segunda 04/01 seria o 7º dia.
			val historico = (1L..6L).map { aloca(1, SEGUNDA.minusDays(it)) }
			val ctx = contexto(pessoa(1), semanas = 1, historico = historico)
			val v = validador.validar(listOf(aloca(1, SEGUNDA)), ctx).violacoes
			assertEquals(CodigoRegra.DIAS_SEGUIDOS, v.single().regra)
			assertEquals(SEGUNDA, v.single().data)
		}
	}

	@Nested
	inner class Domingos {
		/** Folga segunda e terça, trabalha de quarta a domingo. */
		private fun quartaADomingo(semanas: Int) = (0 until semanas * 7).map { dia(it.toLong()) }
			.filter { it.dayOfWeek.value >= 3 }.map { aloca(1, it) }

		@Test
		fun `comercio - tres domingos seguidos e proibido`() {
			val ctx = contexto(pessoa(1), semanas = 3)
			assertTrue(CodigoRegra.DOMINGO_COMERCIO in validador.codigos(quartaADomingo(3), ctx))
		}

		@Test
		fun `comercio - dois domingos seguidos pode`() {
			val turnos = quartaADomingo(3).filter { it.data != dia(20) }
			val ctx = contexto(pessoa(1), semanas = 3)
			assertFalse(CodigoRegra.DOMINGO_COMERCIO in validador.codigos(turnos, ctx))
		}

		@Test
		fun `fora do comercio so avisa se nao houver nenhum domingo`() {
			val ctx = contexto(pessoa(1), semanas = 4, politica = Politica(comercio = false))
			val v = validador.validar(quartaADomingo(4), ctx).violacoes
			assertEquals(listOf(CodigoRegra.DOMINGO_PREFERENCIAL), v.map { it.regra })
			assertEquals(Gravidade.ALERTA, v.single().gravidade)
		}
	}

	@Nested
	inner class Descanso {
		@Test
		fun `fechar as 22h e abrir as 7h quebra as 11 horas`() {
			val ctx = contexto(pessoa(1), semanas = 1)
			val v = validador.validar(listOf(aloca(1, dia(0), FECHAMENTO), aloca(1, dia(1), ABERTURA)), ctx).violacoes
			assertEquals(CodigoRegra.INTERJORNADA, v.single().regra)
			assertTrue("9h" in v.single().mensagem)
		}

		@Test
		fun `uma folga no meio exige 35 horas de descanso`() {
			// Fecha sábado às 22h, folga domingo, abre segunda às 7h: 33 h.
			val ctx = contexto(pessoa(1), semanas = 2)
			val turnos = listOf(aloca(1, dia(5), FECHAMENTO), aloca(1, dia(7), ABERTURA))
			val v = validador.validar(turnos, ctx).violacoes.single()
			assertEquals(CodigoRegra.DESCANSO_SEMANAL, v.regra)
			assertTrue("33h" in v.mensagem && "35h" in v.mensagem, v.mensagem)
		}

		@Test
		fun `abrir mais tarde depois da folga resolve`() {
			val ctx = contexto(pessoa(1), semanas = 2)
			val turnos = listOf(aloca(1, dia(5), FECHAMENTO), aloca(1, dia(7), turno("09:00", "18:00", "13:00", 60)))
			assertEquals(emptyList(), validador.codigos(turnos, ctx))
		}

		@Test
		fun `duas folgas seguidas exigem 59 horas`() {
			// Fecha sexta às 22h, folga sábado e domingo, abre segunda às 7h: 57 h.
			val ctx = contexto(pessoa(1), semanas = 2)
			val curto = listOf(aloca(1, dia(4), FECHAMENTO), aloca(1, dia(7), ABERTURA))
			assertEquals(listOf(CodigoRegra.DESCANSO_SEMANAL), validador.codigos(curto, ctx))
			val certo = listOf(aloca(1, dia(4), FECHAMENTO), aloca(1, dia(7), turno("09:00", "18:00", "13:00", 60)))
			assertEquals(emptyList(), validador.codigos(certo, ctx))
		}
	}

	@Nested
	inner class Jornada {
		@Test
		fun `intervalo de almoco conforme o tamanho do turno`() {
			val ctx = contexto(pessoa(1), semanas = 1)
			assertEquals(listOf(CodigoRegra.INTERVALO), validador.codigos(listOf(aloca(1, dia(0), turno("08:00", "15:00"))), ctx))
			assertEquals(listOf(CodigoRegra.INTERVALO), validador.codigos(listOf(aloca(1, dia(0), turno("08:00", "13:00"))), ctx))
			assertEquals(emptyList(), validador.codigos(listOf(aloca(1, dia(0), turno("08:00", "13:15", "10:00", 15))), ctx))
			assertEquals(emptyList(), validador.codigos(listOf(aloca(1, dia(0), turno("08:00", "12:00"))), ctx))
		}

		@Test
		fun `mais de 10 horas no dia e proibido`() {
			val ctx = contexto(pessoa(1), semanas = 1, politica = Politica(acordoCompensacao = true))
			val longo = turno("07:00", "18:30", "12:00", 60)
			assertTrue(CodigoRegra.JORNADA_DIARIA in validador.codigos(listOf(aloca(1, dia(0), longo)), ctx))
		}

		@Test
		fun `sem acordo de compensacao 8h24 por dia vira hora extra`() {
			val oitoEVinteQuatro = turno("07:00", "16:24", "11:00", 60)
			val turnos = (0L..4L).map { aloca(1, dia(it), oitoEVinteQuatro) }
			val semAcordo = contexto(pessoa(1, carga = 42 * 60), semanas = 1)
			val v = validador.validar(turnos, semAcordo).violacoes.single()
			assertEquals(CodigoRegra.HORA_EXTRA, v.regra)
			assertTrue("2h" in v.mensagem, v.mensagem)

			val comAcordo = contexto(pessoa(1, carga = 42 * 60), semanas = 1, politica = Politica(acordoCompensacao = true))
			assertEquals(emptyList(), validador.codigos(turnos, comAcordo))
		}

		@Test
		fun `hora extra semanal acima da carga do contrato`() {
			val ctx = contexto(pessoa(1, carga = 30 * 60), semanas = 1)
			val s = CalculoHoras.semanas(ctx.funcionarios.getValue(1), cincoPorDois(1, semanas = 1), ctx).single()
			assertEquals(40 * 60, s.trabalhadoMin)
			assertEquals(10 * 60, s.extraSemanalMin)
			assertEquals(0, s.extraDiariaMin)
		}

		@Test
		fun `contrato de 44 horas depois da virada`() {
			val ctx = contexto(pessoa(1, carga = 44 * 60), semanas = 1)
			val v = validador.validar(emptyList(), ctx).violacoes.single()
			assertEquals(CodigoRegra.CONTRATO_ACIMA_DO_TETO, v.regra)
			assertEquals(42 * 60, ctx.funcionarios.getValue(1).cargaEfetivaMin(ctx.regimeDaSemana(0)))
		}

		@Test
		fun `hora noturna reduzida`() {
			// 20h à meia-noite: 2 h de relógio depois das 22h contam 2h17.
			val t = turno("20:00", "00:00")
			assertEquals(120, CalculoHoras.noturnoRealMin(t))
			assertEquals(137, CalculoHoras.noturnoComputadoMin(t))
			assertEquals(4 * 60 + 17, CalculoHoras.computadoMin(t))
			// Madrugada: 4h às 6h tem 1 h noturna.
			assertEquals(60, CalculoHoras.noturnoRealMin(turno("04:00", "06:00")))
		}
	}

	@Nested
	inner class MenorEAprendiz {
		@Test
		fun `menor de 18 nao entra no horario noturno`() {
			val ctx = contexto(pessoa(1, menor = true), semanas = 1)
			val noite = turno("16:00", "22:30", "19:00", 60)
			assertEquals(listOf(CodigoRegra.MENOR_NOTURNO), validador.codigos(listOf(aloca(1, dia(0), noite)), ctx))
		}

		@Test
		fun `menor de 18 nao faz hora extra`() {
			val ctx = contexto(pessoa(1, menor = true), semanas = 1)
			val nove = turno("07:00", "17:00", "11:00", 60)
			val codigos = validador.codigos((0L..4L).map { aloca(1, dia(it), nove) }, ctx)
			assertEquals(listOf(CodigoRegra.MENOR_HORA_EXTRA), codigos)
		}

		@Test
		fun `aprendiz ate 6 horas no dia`() {
			val ctx = contexto(pessoa(1, aprendiz = true, carga = 30 * 60), semanas = 1)
			assertTrue(CodigoRegra.APRENDIZ_JORNADA in validador.codigos(listOf(aloca(1, dia(0), ABERTURA)), ctx))
			assertEquals(emptyList(), validador.codigos(listOf(aloca(1, dia(0), turno("08:00", "14:15", "11:00", 15))), ctx))
		}
	}

	@Nested
	inner class Cadastro {
		@Test
		fun `ausencia, funcao errada e dois turnos no dia`() {
			val ferias = Ausencia(TipoAusencia.FERIAS, dia(0), dia(2))
			val ctx = contexto(pessoa(1, ausencias = listOf(ferias)), semanas = 1)
			val codigos = validador.codigos(
				listOf(aloca(1, dia(1)), aloca(1, dia(3), funcao = COZINHA), aloca(1, dia(4), CURTO), aloca(1, dia(4), turno("18:00", "21:00"))),
				ctx,
			)
			assertTrue(CodigoRegra.AUSENCIA in codigos)
			assertTrue(CodigoRegra.FUNCAO in codigos)
			assertTrue(CodigoRegra.TURNO_DUPLO in codigos)
		}
	}

	@Nested
	inner class Feriados {
		private val quarta = dia(2)
		private val feriado = mapOf(quarta to "Aniversário da cidade")

		@Test
		fun `feriado no comercio sem convencao e sem folga extra`() {
			val ctx = contexto(pessoa(1), semanas = 1, feriados = feriado)
			val codigos = validador.codigos(cincoPorDois(1, semanas = 1), ctx)
			assertEquals(setOf(CodigoRegra.FERIADO_SEM_CONVENCAO, CodigoRegra.FERIADO_EM_DOBRO), codigos.toSet())
		}

		@Test
		fun `com convencao e uma folga a mais na semana nao ha alerta`() {
			val ctx = contexto(pessoa(1), semanas = 1, feriados = feriado, politica = Politica(convencaoPermiteFeriado = true))
			val quatroDias = cincoPorDois(1, semanas = 1).filter { it.data != dia(4) }
			assertEquals(emptyList(), validador.codigos(quatroDias, ctx))
		}

		@Test
		fun `loja fechada no feriado nao pede cobertura`() {
			val demandas = demandaTodoDia(CAIXA, "08:00", "12:00", 1)
			val aberto = contexto(pessoa(1), semanas = 1, feriados = feriado, demandas = demandas)
			val fechado = aberto.copy(politica = Politica(abreEmFeriados = false))
			assertTrue(aberto.demandasDo(quarta).isNotEmpty())
			assertTrue(fechado.demandasDo(quarta).isEmpty())
		}
	}

	@Nested
	inner class Cobertura {
		@Test
		fun `buraco agrupado em faixa com a pior falta`() {
			val demandas = listOf(Demanda(CAIXA, DiaCobertura.SEG, hora("10:00"), hora("14:00"), 2))
			val ctx = contexto(pessoa(1), semanas = 1, demandas = demandas)
			val buracos = validador.validar(listOf(aloca(1, dia(0), turno("08:00", "12:00"))), ctx).mapa.buracos()
			assertEquals(2, buracos.size)
			assertEquals(Buraco(dia(0), CAIXA, 600, 720, 1, 120), buracos[0])
			assertEquals(Buraco(dia(0), CAIXA, 720, 840, 2, 240), buracos[1])
		}

		@Test
		fun `quem esta no intervalo nao cobre`() {
			val demandas = listOf(Demanda(CAIXA, DiaCobertura.SEG, hora("07:00"), hora("16:00"), 1))
			val ctx = contexto(pessoa(1), semanas = 1, demandas = demandas)
			val buraco = validador.validar(listOf(aloca(1, dia(0))), ctx).mapa.buracos().single()
			assertEquals(11 * 60, buraco.inicioMin)
			assertEquals(12 * 60, buraco.fimMin)
		}

		@Test
		fun `turno que passa da meia-noite cobre o dia seguinte`() {
			val demandas = listOf(Demanda(CAIXA, DiaCobertura.TER, hora("00:00"), hora("01:00"), 1))
			val ctx = contexto(pessoa(1), semanas = 1, demandas = demandas)
			val r = validador.validar(listOf(aloca(1, dia(0), turno("19:00", "01:00", "22:00", 15))), ctx)
			assertEquals(0, r.mapa.deficitTotal())
		}
	}
}
