package io.github.taylorhdrescher.folga.regras

import org.junit.jupiter.api.Nested
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class TempoETabelaTest {

	@Nested
	inner class Turnos {
		@Test
		fun `turno que passa da meia-noite termina no dia seguinte`() {
			val t = turno("18:00", "00:30", "21:00", 60)
			assertEquals(390, t.duracaoMin)
			assertEquals(330, t.trabalhadoMin)
			assertEquals(LocalDate.of(2027, 1, 5).atTime(0, 30), t.fimEm(LocalDate.of(2027, 1, 4)))
			assertEquals(listOf(Trecho(1080, 1260), Trecho(1320, 1470)), t.trechos)
		}

		@Test
		fun `intervalo fora do turno e recusado`() {
			assertThrows<IllegalArgumentException> { turno("08:00", "12:00", "13:00", 60) }
			assertThrows<IllegalArgumentException> { turno("08:00", "12:00", "08:00", 60) }
			assertThrows<IllegalArgumentException> { turno("08:00", "12:00", "11:30", 30) }
		}

		@Test
		fun `turno de mais de 14 horas e recusado`() {
			assertThrows<IllegalArgumentException> { turno("06:00", "21:00") }
		}

		@Test
		fun `periodo sempre comeca na segunda`() {
			assertThrows<IllegalArgumentException> { Periodo(SEGUNDA.plusDays(1), 4) }
			val p = Periodo(SEGUNDA, 4)
			assertEquals(28, p.totalDias)
			assertEquals(LocalDate.of(2027, 1, 31), p.fim)
			assertEquals(3, p.semanaDe(LocalDate.of(2027, 1, 25)))
		}

		@Test
		fun `duracao formatada`() {
			assertEquals("8h24", formatarDuracao(504))
			assertEquals("42h", formatarDuracao(2520))
			assertEquals("45min", formatarDuracao(45))
		}
	}

	@Nested
	inner class Jornada {
		@Test
		fun `o teto cai de 44 para 42 e depois para 40 horas`() {
			assertEquals(44, TabelaJornada.vigenteEm(LocalDate.of(2026, 12, 15)).tetoHoras)
			assertEquals(42, TabelaJornada.vigenteEm(LocalDate.of(2026, 12, 16)).tetoHoras)
			assertEquals(42, TabelaJornada.vigenteEm(LocalDate.of(2027, 12, 15)).tetoHoras)
			assertEquals(40, TabelaJornada.vigenteEm(LocalDate.of(2027, 12, 16)).tetoHoras)
		}

		@Test
		fun `duas folgas por semana so depois da emenda`() {
			assertEquals(1, TabelaJornada.vigenteEm(LocalDate.of(2026, 1, 1)).folgasSemanais)
			assertEquals(2, TabelaJornada.vigenteEm(LocalDate.of(2027, 1, 1)).folgasSemanais)
		}

		@Test
		fun `divisor do salario-hora`() {
			assertEquals(220, TabelaJornada.divisor(44 * 60))
			assertEquals(210, TabelaJornada.divisor(42 * 60))
			assertEquals(200, TabelaJornada.divisor(40 * 60))
			assertEquals(150, TabelaJornada.divisor(30 * 60))
		}

		@Test
		fun `a semana da virada ja segue o regime novo`() {
			// 13/12/2027 é segunda; a virada para 40 h é na quinta, 16/12.
			val ctx = contexto(pessoa(1), semanas = 2, inicio = LocalDate.of(2027, 12, 6))
			assertEquals(42, ctx.regimeDaSemana(0).tetoHoras)
			assertEquals(40, ctx.regimeDaSemana(1).tetoHoras)
		}

		@Test
		fun `proximo regime para a contagem regressiva`() {
			assertEquals(LocalDate.of(2027, 12, 16), TabelaJornada.proximoDepois(LocalDate.of(2026, 12, 30))?.desde)
			assertEquals(null, TabelaJornada.proximoDepois(LocalDate.of(2028, 1, 1)))
		}
	}

	@Nested
	inner class Feriados {
		@Test
		fun `pascoa e sexta-feira da paixao`() {
			assertEquals(LocalDate.of(2026, 4, 5), FeriadosNacionais.pascoa(2026))
			assertEquals(LocalDate.of(2027, 3, 28), FeriadosNacionais.pascoa(2027))
			assertEquals("Sexta-feira da Paixão", FeriadosNacionais.doAno(2027)[LocalDate.of(2027, 3, 26)])
		}

		@Test
		fun `consciencia negra e feriado nacional`() {
			assertTrue(LocalDate.of(2027, 11, 20) in FeriadosNacionais.doAno(2027))
		}

		@Test
		fun `feriados entre duas datas atravessando o ano`() {
			val f = FeriadosNacionais.entre(LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 10))
			assertEquals(setOf(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 1)), f.keys)
		}
	}

	@Nested
	inner class Licenca {
		@Test
		fun `licenca-paternidade cresce ano a ano`() {
			assertEquals(5, LicencaPaternidade.dias(LocalDate.of(2026, 12, 31), false))
			assertEquals(10, LicencaPaternidade.dias(LocalDate.of(2027, 1, 1), false))
			assertEquals(15, LicencaPaternidade.dias(LocalDate.of(2028, 3, 1), false))
			assertEquals(20, LicencaPaternidade.dias(LocalDate.of(2029, 3, 1), false))
			assertEquals(25, LicencaPaternidade.dias(LocalDate.of(2027, 3, 1), true))
		}

		@Test
		fun `estabilidade ate um mes depois do fim`() {
			val licenca = LicencaPaternidade.ausencia(LocalDate.of(2027, 1, 11), false)
			assertEquals(LocalDate.of(2027, 1, 20), licenca.fim)
			assertEquals(LocalDate.of(2027, 2, 20), LicencaPaternidade.estabilidadeAte(licenca))
		}
	}
}
