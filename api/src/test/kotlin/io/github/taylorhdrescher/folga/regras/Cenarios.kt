package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate
import java.time.LocalTime

/*
 * Atalhos para montar cenários nos testes sem repetir código.
 * Datas de referência: 04/01/2027 é uma segunda-feira, já no regime de 42 h.
 */

val SEGUNDA: LocalDate = LocalDate.of(2027, 1, 4)

const val CAIXA = 1L
const val COZINHA = 2L

fun hora(texto: String): LocalTime = LocalTime.parse(texto)

/** turno("08:00", "17:00", "12:00", 60) */
fun turno(inicio: String, fim: String, intervalo: String? = null, intervaloMin: Int = 0): Turno =
	Turno(hora(inicio), hora(fim), intervalo?.let(::hora), intervaloMin)

/** 8 h de trabalho com 1 h de almoço. */
val ABERTURA = turno("07:00", "16:00", "11:00", 60)
val FECHAMENTO = turno("13:00", "22:00", "17:00", 60)
val CURTO = turno("10:00", "14:00")

fun pessoa(
	id: Long,
	carga: Int = 40 * 60,
	funcoes: Set<Long> = setOf(CAIXA),
	salario: Long = 210_000,
	menor: Boolean = false,
	aprendiz: Boolean = false,
	ausencias: List<Ausencia> = emptyList(),
) = Funcionario(id, "Pessoa $id", funcoes, carga, salario, menor, aprendiz, ausencias = ausencias)

fun contexto(
	vararg pessoas: Funcionario,
	semanas: Int = 4,
	inicio: LocalDate = SEGUNDA,
	demandas: List<Demanda> = emptyList(),
	feriados: Map<LocalDate, String> = emptyMap(),
	politica: Politica = Politica(),
	historico: List<Alocacao> = emptyList(),
) = Contexto(Periodo(inicio, semanas), pessoas.associateBy { it.id }, demandas, feriados, politica, historico)

fun aloca(pessoa: Long, data: LocalDate, t: Turno = ABERTURA, funcao: Long = CAIXA) = Alocacao(pessoa, data, funcao, t)

/** Turnos de segunda a sexta (5x2 clássica) nas [semanas] a partir de [inicio]. */
fun cincoPorDois(pessoa: Long, semanas: Int = 4, inicio: LocalDate = SEGUNDA, t: Turno = ABERTURA): List<Alocacao> =
	(0 until semanas * 7).map { inicio.plusDays(it.toLong()) }
		.filter { it.dayOfWeek.value <= 5 }
		.map { aloca(pessoa, it, t) }

fun Validador.codigos(alocacoes: List<Alocacao>, ctx: Contexto): List<CodigoRegra> =
	validar(alocacoes, ctx).violacoes.map { it.regra }

fun demandaTodoDia(funcao: Long, inicio: String, fim: String, quantidade: Int) =
	DiaCobertura.entries.filter { it != DiaCobertura.FERIADO }.map { Demanda(funcao, it, hora(inicio), hora(fim), quantidade) }
