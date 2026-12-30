package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate
import java.time.Month

/**
 * Feriados nacionais (Lei 662/1949, Lei 6.802/1980, Lei 14.759/2023) e a
 * Sexta-feira da Paixão, que é religiosa e declarada por lei municipal
 * (Lei 9.093/1995), mas vale em quase todo o país. Feriados estaduais e
 * municipais a empresa cadastra.
 */
object FeriadosNacionais {

	fun doAno(ano: Int): Map<LocalDate, String> {
		val pascoa = pascoa(ano)
		return sortedMapOf(
			LocalDate.of(ano, Month.JANUARY, 1) to "Confraternização Universal",
			pascoa.minusDays(2) to "Sexta-feira da Paixão",
			LocalDate.of(ano, Month.APRIL, 21) to "Tiradentes",
			LocalDate.of(ano, Month.MAY, 1) to "Dia do Trabalho",
			LocalDate.of(ano, Month.SEPTEMBER, 7) to "Independência",
			LocalDate.of(ano, Month.OCTOBER, 12) to "Nossa Senhora Aparecida",
			LocalDate.of(ano, Month.NOVEMBER, 2) to "Finados",
			LocalDate.of(ano, Month.NOVEMBER, 15) to "Proclamação da República",
			LocalDate.of(ano, Month.NOVEMBER, 20) to "Dia Nacional de Zumbi e da Consciência Negra",
			LocalDate.of(ano, Month.DECEMBER, 25) to "Natal",
		)
	}

	fun entre(inicio: LocalDate, fim: LocalDate): Map<LocalDate, String> =
		(inicio.year..fim.year)
			.flatMap { doAno(it).entries }
			.filter { !it.key.isBefore(inicio) && !it.key.isAfter(fim) }
			.associate { it.key to it.value }

	/** Domingo de Páscoa pelo algoritmo de Meeus/Jones/Butcher (calendário gregoriano). */
	fun pascoa(ano: Int): LocalDate {
		val a = ano % 19
		val b = ano / 100
		val c = ano % 100
		val d = b / 4
		val e = b % 4
		val f = (b + 8) / 25
		val g = (b - f + 1) / 3
		val h = (19 * a + b - d - g + 15) % 30
		val i = c / 4
		val k = c % 4
		val l = (32 + 2 * e + 2 * i - h - k) % 7
		val m = (a + 11 * h + 22 * l) / 451
		val mes = (h + l - 7 * m + 114) / 31
		val dia = ((h + l - 7 * m + 114) % 31) + 1
		return LocalDate.of(ano, mes, dia)
	}
}
