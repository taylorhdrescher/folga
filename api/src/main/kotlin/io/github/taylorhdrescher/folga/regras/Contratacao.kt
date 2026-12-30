package io.github.taylorhdrescher.folga.regras

/**
 * "Não fecha? Quantas horas de contratação faltam?"
 *
 * Para cada função com buraco, imagina uma pessoa nova (id negativo, só
 * na simulação) com cargas diferentes, deixa o gerador encaixá-la SEM
 * mexer no resto da escala e vê quanto do buraco ela tapa. Sugere a menor
 * carga que resolve pelo menos 80% do buraco da função.
 */
object Contratacao {

	const val ID_SIMULADO = -1L
	private const val META = 0.8

	data class Sugestao(
		val funcaoId: Long,
		val cargaSemanalMin: Int,
		val buracoMin: Int,
		val cobertoMin: Int,
		val salarioEstimadoCentavos: Long,
		val turnos: List<Alocacao>,
	) {
		val percentual: Int get() = if (buracoMin == 0) 0 else cobertoMin * 100 / buracoMin
	}

	fun sugerir(ctx: Contexto, modelos: List<Turno>, alocacoes: List<Alocacao>, gerador: Gerador): List<Sugestao> {
		val mapa = MapaCobertura.para(ctx, alocacoes)
		val regime = ctx.regimeDoPeriodo()
		val buracoPorFuncao = mapa.buracos().groupBy { it.funcaoId }.mapValues { (_, b) -> b.sumOf { it.pessoaMinutos } }
		// Cargas possíveis: tempo parcial (CLT, art. 58-A: até 30 h) e integral.
		val cargas = listOf(20 * 60, 30 * 60, 36 * 60, regime.tetoSemanalMin).distinct().filter { it <= regime.tetoSemanalMin }

		return buracoPorFuncao.entries.sortedByDescending { it.value }.mapNotNull { (funcao, buraco) ->
			val salarioHora = salarioHoraMedio(ctx, funcao, regime)
			var melhor: Sugestao? = null
			for (carga in cargas) {
				val nova = Funcionario(ID_SIMULADO, "Nova contratação", setOf(funcao), carga, (salarioHora * TabelaJornada.divisor(carga)).toLong())
				val simulado = ctx.copy(funcionarios = ctx.funcionarios + (ID_SIMULADO to nova))
				val r = gerador.gerar(simulado, modelos, iniciais = alocacoes, livres = setOf(ID_SIMULADO), iteracoes = 3_000)
				val depois = r.validacao.mapa.buracos().filter { it.funcaoId == funcao }.sumOf { it.pessoaMinutos }
				val sugestao = Sugestao(funcao, carga, buraco, buraco - depois, nova.salarioCentavos, r.alocacoes.filter { it.funcionarioId == ID_SIMULADO })
				if (melhor == null || sugestao.cobertoMin > melhor.cobertoMin) melhor = sugestao
				if (sugestao.cobertoMin >= buraco * META) break
			}
			melhor?.takeIf { it.cobertoMin > 0 }
		}
	}

	/** Média do salário-hora de quem já faz a função (ou da equipe toda, se ninguém fizer). */
	private fun salarioHoraMedio(ctx: Contexto, funcao: Long, regime: RegimeJornada): Double {
		val daFuncao = ctx.funcionarios.values.filter { funcao in it.funcoes && it.salarioCentavos > 0 }
		val base = daFuncao.ifEmpty { ctx.funcionarios.values.filter { it.salarioCentavos > 0 } }
		if (base.isEmpty()) return 0.0
		return base.map { Custos.valorHoraCentavos(it.salarioCentavos, it.cargaEfetivaMin(regime)) }.average()
	}
}
