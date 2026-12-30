package io.github.taylorhdrescher.folga.regras

import kotlin.math.roundToLong

/**
 * Quanto a escala custa. É uma ESTIMATIVA para decidir, não a folha de
 * pagamento: não entram encargos (INSS, FGTS), reflexos da hora extra no
 * descanso semanal (Súmula 172 do TST) nem o que a convenção coletiva
 * mudar.
 *
 * - Salário-hora = salário ÷ divisor (carga × 5: 220, 210 ou 200).
 *   O salário não muda quando o teto cai, então a hora fica mais cara.
 * - Hora extra: +50% (CLT, art. 59, §1º).
 * - Adicional noturno: +20% sobre a hora noturna reduzida (CLT, art. 73).
 * - Feriado trabalhado sem folga compensatória: horas em dobro (Súmula 146).
 */
object Custos {

	/** Período → mês: um mês tem em média 30,44 dias. */
	private const val DIAS_MES = 365.25 / 12

	data class PorPessoa(
		val funcionarioId: Long,
		val salarioCentavos: Long,
		val divisor: Int,
		val valorHoraCentavos: Long,
		val trabalhadoMin: Int,
		val extraMin: Int,
		val extraCentavos: Long,
		val noturnoMin: Int,
		val noturnoCentavos: Long,
		val feriadoMin: Int,
		val feriadoCentavos: Long,
	) {
		val adicionaisCentavos: Long get() = extraCentavos + noturnoCentavos + feriadoCentavos
	}

	data class Resumo(
		val pessoas: List<PorPessoa>,
		val folhaMensalCentavos: Long,
		val adicionaisMensaisCentavos: Long,
		val horasTrabalhadasMensaisMin: Int,
	) {
		val totalMensalCentavos: Long get() = folhaMensalCentavos + adicionaisMensaisCentavos

		/** Quanto custa, em média, cada hora efetivamente escalada. */
		val custoPorHoraCentavos: Long
			get() = if (horasTrabalhadasMensaisMin == 0) 0 else totalMensalCentavos * 60 / horasTrabalhadasMensaisMin
	}

	fun valorHoraCentavos(salarioCentavos: Long, cargaSemanalMin: Int): Double {
		val divisor = TabelaJornada.divisor(cargaSemanalMin)
		return if (divisor == 0) 0.0 else salarioCentavos.toDouble() / divisor
	}

	fun calcular(alocacoes: List<Alocacao>, ctx: Contexto): Resumo {
		val fator = DIAS_MES / ctx.periodo.totalDias
		val porPessoa = alocacoes.groupBy { it.funcionarioId }
		val regime = ctx.regimeDoPeriodo()
		val pessoas = ctx.funcionarios.values.sortedBy { it.id }.map { f ->
			val turnos = porPessoa[f.id].orEmpty().filter { ctx.periodo.contem(it.data) }
			val carga = f.cargaEfetivaMin(regime)
			val valorHora = valorHoraCentavos(f.salarioCentavos, carga)
			val semanas = CalculoHoras.semanas(f, turnos, ctx)
			val extra = semanas.sumOf { it.extraMin }
			val noturno = semanas.sumOf { it.noturnoComputadoMin }
			val feriado = feriadoEmDobroMin(turnos, ctx)
			PorPessoa(
				funcionarioId = f.id,
				salarioCentavos = f.salarioCentavos,
				divisor = TabelaJornada.divisor(carga),
				valorHoraCentavos = valorHora.roundToLong(),
				trabalhadoMin = semanas.sumOf { it.trabalhadoMin },
				extraMin = extra,
				extraCentavos = (extra / 60.0 * valorHora * 1.5 * fator).roundToLong(),
				noturnoMin = noturno,
				noturnoCentavos = (noturno / 60.0 * valorHora * 0.2 * fator).roundToLong(),
				feriadoMin = feriado,
				feriadoCentavos = (feriado / 60.0 * valorHora * 2 * fator).roundToLong(),
			)
		}
		return Resumo(
			pessoas = pessoas,
			folhaMensalCentavos = pessoas.sumOf { it.salarioCentavos },
			adicionaisMensaisCentavos = pessoas.sumOf { it.adicionaisCentavos },
			horasTrabalhadasMensaisMin = (pessoas.sumOf { it.trabalhadoMin } * fator).toInt(),
		)
	}

	/** Minutos em feriado numa semana sem folga extra (pagos em dobro). */
	private fun feriadoEmDobroMin(turnos: List<Alocacao>, ctx: Contexto): Int {
		val dias = turnos.map { it.data }.toSet()
		return turnos.filter { ctx.ehFeriado(it.data) }.filter { t ->
			val semana = ctx.periodo.semanaDe(t.data)
			val inicio = ctx.periodo.inicioDaSemana(semana)
			val livres = (0L..6L).count { inicio.plusDays(it) !in dias }
			livres <= ctx.regimeDaSemana(semana).folgasSemanais
		}.sumOf { CalculoHoras.computadoMin(it.turno) }
	}
}
