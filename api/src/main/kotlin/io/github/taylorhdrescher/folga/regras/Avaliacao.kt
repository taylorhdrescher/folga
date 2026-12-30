package io.github.taylorhdrescher.folga.regras

import java.time.DayOfWeek

/**
 * A nota de uma escala (0 a 100), calculada do mesmo jeito para a escala
 * que o gerador fez e para a que o gerente editou à mão:
 * - 70% cobertura: quanto da necessidade de gente foi atendida;
 * - 15% justiça nos domingos (entre quem faz as mesmas funções): diferença entre quem mais e quem menos
 *   trabalha domingo;
 * - 15% preferências de folga atendidas.
 */
object Avaliacao {

	data class Nota(
		val pontos: Int,
		val coberturaPercentual: Double,
		val justicaDomingos: Double,
		val preferenciasAtendidas: Int,
		val preferenciasTotal: Int,
		val horasExtrasMin: Int,
		val domingosPorPessoa: Map<Long, Int>,
	)

	fun nota(alocacoes: List<Alocacao>, ctx: Contexto, validacao: Validador.Resultado): Nota {
		val exigido = validacao.mapa.exigidoTotal()
		val cobertura = if (exigido == 0) 1.0 else (exigido - validacao.mapa.deficitTotal()).toDouble() / exigido
		val porPessoa = alocacoes.groupBy { it.funcionarioId }
		val domingos = ctx.funcionarios.keys.associateWith { id ->
			porPessoa[id].orEmpty().count { it.data.dayOfWeek == DayOfWeek.SUNDAY && ctx.periodo.contem(it.data) }
		}
		// Justiça = comparar quem faz o mesmo trabalho (o forno e o caixa têm
		// demandas de domingo diferentes). Fica de fora quem esteve ausente em
		// algum domingo e quem pediu para folgar no domingo. Diferença de 1
		// domingo é o melhor possível quando a conta não fecha certinho.
		val elegiveis = ctx.funcionarios.values.filter { f ->
			DayOfWeek.SUNDAY !in f.folgasPreferidas &&
				ctx.periodo.dias.filter { it.dayOfWeek == DayOfWeek.SUNDAY }.all { f.ausenteEm(it) == null }
		}
		val maiorDiferenca = elegiveis.groupBy { it.funcoes }.values.filter { it.size >= 2 }
			.maxOfOrNull { grupo -> grupo.maxOf { domingos.getValue(it.id) } - grupo.minOf { domingos.getValue(it.id) } } ?: 0
		val justica = (1.0 - (maiorDiferenca - 1).coerceAtLeast(0).toDouble() / ctx.periodo.semanas).coerceIn(0.0, 1.0)

		var total = 0
		var atendidas = 0
		for (f in ctx.funcionarios.values) {
			val dias = porPessoa[f.id].orEmpty().map { it.data }.toSet()
			for (data in ctx.periodo.dias.filter { it.dayOfWeek in f.folgasPreferidas }) {
				total++
				if (data !in dias) atendidas++
			}
		}
		val preferencias = if (total == 0) 1.0 else atendidas.toDouble() / total
		val extras = ctx.funcionarios.values.sumOf { f ->
			CalculoHoras.semanas(f, porPessoa[f.id].orEmpty(), ctx).sumOf { it.extraMin }
		}
		val pontos = Math.round(100 * (0.7 * cobertura + 0.15 * justica + 0.15 * preferencias)).toInt()
		return Nota(pontos, cobertura * 100, justica * 100, atendidas, total, extras, domingos)
	}
}
