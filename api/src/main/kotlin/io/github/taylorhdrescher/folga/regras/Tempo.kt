package io.github.taylorhdrescher.folga.regras

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/*
 * Como o tempo é representado nas regras.
 *
 * Tudo vira MINUTOS contados a partir da meia-noite do dia em que o turno
 * começa. Um turno das 20:00 à 00:30 vai do minuto 1200 ao 1470 (passa de
 * 1440, que é a meia-noite seguinte). Fazer conta com números inteiros é
 * mais simples e mais rápido do que com datas, e o gerador faz milhares
 * dessas contas por segundo.
 */

const val MINUTOS_DIA = 1440

/** A cobertura é conferida em fatias de 15 minutos: 96 por dia. */
const val FATIA_MIN = 15
const val FATIAS_DIA = MINUTOS_DIA / FATIA_MIN

fun LocalTime.emMinutos(): Int = hour * 60 + minute

/** Um pedaço contínuo de trabalho, em minutos desde a meia-noite do dia do turno. Fim exclusivo. */
data class Trecho(val inicio: Int, val fim: Int) {
	val minutos: Int get() = fim - inicio

	fun intersecao(outro: Trecho): Int = maxOf(0, minOf(fim, outro.fim) - maxOf(inicio, outro.inicio))
}

/**
 * Um turno: começo, fim e o intervalo de refeição (se houver).
 *
 * Se o fim for menor ou igual ao começo, o turno termina no dia seguinte
 * (ex.: 18:00 às 00:00). O intervalo precisa ficar inteiro dentro do turno.
 */
data class Turno(
	val inicio: LocalTime,
	val fim: LocalTime,
	val intervaloInicio: LocalTime? = null,
	val intervaloMin: Int = 0,
) {
	/** Duração total, com o intervalo. */
	val duracaoMin: Int

	init {
		val bruto = fim.emMinutos() - inicio.emMinutos()
		duracaoMin = if (bruto <= 0) bruto + MINUTOS_DIA else bruto
		require(duracaoMin <= 14 * 60) { "Um turno não pode passar de 14 horas." }
		require(intervaloMin in 0..300) { "O intervalo precisa ter entre 0 e 5 horas." }
		require((intervaloInicio == null) == (intervaloMin == 0)) {
			"Informe o horário e a duração do intervalo (ou nenhum dos dois)."
		}
		if (intervaloInicio != null) {
			val deslocamento = minutosDesdeInicio(intervaloInicio)
			require(deslocamento > 0 && deslocamento + intervaloMin < duracaoMin) {
				"O intervalo precisa começar e terminar dentro do turno."
			}
		}
	}

	val inicioMin: Int get() = inicio.emMinutos()

	/** Tempo de trabalho de relógio, sem o intervalo. */
	val trabalhadoMin: Int get() = duracaoMin - intervaloMin

	/** Os pedaços de trabalho (um, ou dois se houver intervalo). */
	val trechos: List<Trecho>
		get() {
			val a = inicioMin
			val b = inicioMin + duracaoMin
			val pausa = intervaloInicio ?: return listOf(Trecho(a, b))
			val p = a + minutosDesdeInicio(pausa)
			return listOf(Trecho(a, p), Trecho(p + intervaloMin, b))
		}

	fun inicioEm(dia: LocalDate): LocalDateTime = dia.atTime(inicio)

	fun fimEm(dia: LocalDate): LocalDateTime = dia.atTime(inicio).plusMinutes(duracaoMin.toLong())

	private fun minutosDesdeInicio(hora: LocalTime): Int {
		val d = hora.emMinutos() - inicioMin
		return if (d < 0) d + MINUTOS_DIA else d
	}

	override fun toString(): String = "%s–%s".format(inicio, fim)
}

/**
 * O período de uma escala: sempre começa numa segunda-feira e tem semanas
 * inteiras (de segunda a domingo), porque as regras de folga e de horas
 * são contadas por semana.
 */
data class Periodo(val inicio: LocalDate, val semanas: Int) {
	init {
		require(inicio.dayOfWeek == DayOfWeek.MONDAY) { "A escala começa numa segunda-feira." }
		require(semanas in 1..6) { "A escala tem de 1 a 6 semanas." }
	}

	val totalDias: Int get() = semanas * 7
	val fim: LocalDate get() = inicio.plusDays(totalDias - 1L)
	val dias: List<LocalDate> get() = (0 until totalDias).map { inicio.plusDays(it.toLong()) }

	fun contem(data: LocalDate): Boolean = !data.isBefore(inicio) && !data.isAfter(fim)

	/** Posição do dia no período (0 = primeira segunda-feira). */
	fun indice(data: LocalDate): Int = java.time.temporal.ChronoUnit.DAYS.between(inicio, data).toInt()

	fun inicioDaSemana(semana: Int): LocalDate = inicio.plusWeeks(semana.toLong())

	fun semanaDe(data: LocalDate): Int = indice(data) / 7
}

/** Formata minutos como "8h24" ou "45min". */
fun formatarDuracao(minutos: Int): String {
	val h = minutos / 60
	val m = minutos % 60
	return when {
		h == 0 -> "${m}min"
		m == 0 -> "${h}h"
		else -> "%dh%02d".format(h, m)
	}
}
