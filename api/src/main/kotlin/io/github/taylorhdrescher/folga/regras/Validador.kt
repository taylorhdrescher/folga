package io.github.taylorhdrescher.folga.regras

/**
 * Confere uma escala inteira contra todas as regras.
 *
 * É o MESMO validador para o gerador automático, para o arrastar e soltar
 * na tela e para a troca de folga entre colegas: uma regra, um lugar. Se
 * uma regra mudar, muda para todo mundo ao mesmo tempo.
 */
class Validador(private val regras: List<RegraIndividual> = RegrasIndividuais.TODAS) {

	data class Resultado(
		val violacoes: List<Violacao>,
		val mapa: MapaCobertura,
	) {
		val bloqueios: List<Violacao> get() = violacoes.filter { it.bloqueia }
		val podePublicar: Boolean get() = bloqueios.isEmpty()
	}

	/** As violações de uma pessoa (sem a cobertura, que depende de todo mundo). */
	fun doFuncionario(funcionario: Funcionario, alocacoes: List<Alocacao>, ctx: Contexto): List<Violacao> {
		val turnos = (ctx.historico.filter { it.funcionarioId == funcionario.id } +
			alocacoes.filter { it.funcionarioId == funcionario.id })
			.sortedBy { it.inicio }
		val saida = mutableListOf<Violacao>()
		for (regra in regras) regra.avaliar(funcionario, turnos, ctx, saida)
		return saida
	}

	fun validar(alocacoes: List<Alocacao>, ctx: Contexto): Resultado {
		val porPessoa = alocacoes.groupBy { it.funcionarioId }
		val violacoes = mutableListOf<Violacao>()
		for (funcionario in ctx.funcionarios.values.sortedBy { it.id }) {
			violacoes += doFuncionario(funcionario, porPessoa[funcionario.id].orEmpty(), ctx)
		}
		// Turno de alguém que não está na equipe (desligado, por exemplo).
		porPessoa.keys.filter { it !in ctx.funcionarios }.forEach { id ->
			violacoes += Violacao(CodigoRegra.FUNCAO, "Há turnos de alguém que não faz mais parte da equipe.", id, null)
		}
		val mapa = MapaCobertura.para(ctx, alocacoes)
		for (b in mapa.buracos()) {
			violacoes += Violacao(
				CodigoRegra.COBERTURA,
				"${b.data.curta()} das ${hora(b.inicioMin)} às ${hora(b.fimMin)}: falta${if (b.faltam > 1) "m" else ""} ${b.faltam}.",
				null, b.data, b.funcaoId,
			)
		}
		return Resultado(violacoes, mapa)
	}

	private fun hora(minutos: Int) = "%02d:%02d".format(minutos / 60 % 24, minutos % 60)
}
