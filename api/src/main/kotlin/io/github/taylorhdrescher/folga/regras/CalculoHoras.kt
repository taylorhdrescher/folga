package io.github.taylorhdrescher.folga.regras

/**
 * Contas de horas: hora noturna, hora extra do dia e da semana.
 *
 * Hora noturna (CLT, art. 73): das 22h às 5h, e cada 52min30s contam como
 * 1 hora. Na prática, os minutos noturnos valem 8/7 (60 ÷ 52,5). Um turno
 * das 20h à meia-noite tem 2 h de relógio à noite, que contam 2h17.
 */
object CalculoHoras {

	/** As janelas noturnas que um turno (de até 14 h) pode tocar, em minutos do dia do turno. */
	private val JANELAS_NOTURNAS = listOf(
		Trecho(-120, 5 * 60),
		Trecho(22 * 60, MINUTOS_DIA + 5 * 60),
		Trecho(MINUTOS_DIA + 22 * 60, 2 * MINUTOS_DIA + 5 * 60),
	)

	fun noturnoRealMin(turno: Turno): Int =
		turno.trechos.sumOf { trecho -> JANELAS_NOTURNAS.sumOf { trecho.intersecao(it) } }

	fun noturnoComputadoMin(turno: Turno): Int = noturnoRealMin(turno) * 8 / 7

	/** Minutos que contam para a jornada (com a hora noturna reduzida). */
	fun computadoMin(turno: Turno): Int = turno.trabalhadoMin - noturnoRealMin(turno) + noturnoComputadoMin(turno)

	data class Semana(
		val semana: Int,
		val trabalhadoMin: Int,
		val extraDiariaMin: Int,
		val extraSemanalMin: Int,
		val noturnoComputadoMin: Int,
		val cargaEfetivaMin: Int,
	) {
		val extraMin: Int get() = extraDiariaMin + extraSemanalMin
		val normalMin: Int get() = trabalhadoMin - extraMin
	}

	/**
	 * As horas de cada semana do período. Hora extra aparece de dois jeitos:
	 * 1. no dia: o que passar do limite diário (8 h, ou 10 h com acordo de compensação);
	 * 2. na semana: o que, tirando a extra do dia, passar da carga do contrato
	 *    (limitada pelo teto da lei).
	 */
	fun semanas(funcionario: Funcionario, alocacoes: List<Alocacao>, ctx: Contexto): List<Semana> {
		val periodo = ctx.periodo
		val limiteDia = ctx.politica.limiteDiarioNormalMin
		val porSemana = alocacoes.filter { periodo.contem(it.data) }.groupBy { periodo.semanaDe(it.data) }
		return (0 until periodo.semanas).map { semana ->
			val turnos = porSemana[semana].orEmpty()
			val computados = turnos.map { computadoMin(it.turno) }
			val trabalhado = computados.sum()
			val extraDia = computados.sumOf { maxOf(0, it - limiteDia) }
			val carga = funcionario.cargaEfetivaMin(ctx.regimeDaSemana(semana))
			val extraSemana = maxOf(0, trabalhado - extraDia - carga)
			Semana(
				semana = semana,
				trabalhadoMin = trabalhado,
				extraDiariaMin = extraDia,
				extraSemanalMin = extraSemana,
				noturnoComputadoMin = turnos.sumOf { noturnoComputadoMin(it.turno) },
				cargaEfetivaMin = carga,
			)
		}
	}
}
