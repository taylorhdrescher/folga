package io.github.taylorhdrescher.folga.regras

/**
 * A linha do tempo da transição: a MESMA equipe e a MESMA operação em cada
 * regime da [TabelaJornada] (6x1 de 44 h, 5x2 de 42 h, 5x2 de 40 h).
 *
 * Quem tem contrato de tempo integral acompanha o teto de cada regime;
 * quem tem tempo parcial (abaixo do teto de hoje) mantém a carga. O
 * salário é o mesmo nos três: a emenda proíbe reduzir.
 */
object Simulador {

	data class Cenario(
		val regime: RegimeJornada,
		val resultado: Gerador.Resultado,
		val custos: Custos.Resumo,
		val sugestoes: List<Contratacao.Sugestao>,
		/** Horas que a equipe pode trabalhar por semana. */
		val capacidadeSemanalMin: Int,
		/** Horas-pessoa que a operação pede por semana. */
		val necessidadeSemanalMin: Int,
	)

	fun comparar(ctx: Contexto, modelos: List<Turno>, gerador: Gerador): List<Cenario> {
		val tetoHoje = ctx.regimeDoPeriodo().tetoSemanalMin
		return TabelaJornada.REGIMES.takeLast(3).map { regime ->
			val equipe = ctx.funcionarios.mapValues { (_, f) ->
				if (f.cargaSemanalMin >= tetoHoje) f.copy(cargaSemanalMin = regime.tetoSemanalMin) else f
			}
			val cenario = ctx.copy(funcionarios = equipe, regimeFixo = regime)
			val resultado = gerador.gerar(cenario, modelos, iteracoes = 12_000)
			val custos = Custos.calcular(resultado.alocacoes, cenario)
			val sugestoes = Contratacao.sugerir(cenario, modelos, resultado.alocacoes, gerador)
			Cenario(
				regime = regime,
				resultado = resultado,
				custos = custos,
				sugestoes = sugestoes,
				capacidadeSemanalMin = equipe.values.sumOf { it.cargaEfetivaMin(regime) },
				necessidadeSemanalMin = resultado.validacao.mapa.exigidoTotal() * FATIA_MIN / ctx.periodo.semanas,
			)
		}
	}
}
