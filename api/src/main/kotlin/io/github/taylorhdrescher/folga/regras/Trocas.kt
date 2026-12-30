package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate

/**
 * Troca entre colegas: nas datas escolhidas, as duas pessoas trocam o que
 * fazem. Exemplo clássico, "troco meu sábado pelo seu domingo":
 * - sábado: eu trabalho e você folga → depois da troca, você trabalha;
 * - domingo: você trabalha e eu folgo → depois da troca, eu trabalho.
 *
 * A troca só é possível se não criar NENHUM bloqueio novo para as duas
 * pessoas (ex.: alguém ficar 7 dias seguidos, ou ficar sem domingo).
 */
object Trocas {

	data class Analise(val alocacoes: List<Alocacao>, val problemas: List<Violacao>) {
		val possivel: Boolean get() = problemas.isEmpty()
	}

	fun analisar(
		alocacoes: List<Alocacao>,
		ctx: Contexto,
		pessoaA: Long,
		pessoaB: Long,
		datas: Collection<LocalDate>,
		validador: Validador = Validador(),
	): Analise {
		require(pessoaA != pessoaB) { "A troca precisa de duas pessoas diferentes." }
		require(datas.isNotEmpty() && datas.size <= 2) { "Escolha 1 ou 2 dias para trocar." }
		require(datas.all { ctx.periodo.contem(it) }) { "As datas precisam estar dentro da escala." }
		require(datas.any { d -> alocacoes.any { it.data == d && (it.funcionarioId == pessoaA || it.funcionarioId == pessoaB) } }) {
			"Nesses dias as duas pessoas estão de folga: não há o que trocar."
		}

		val novas = alocacoes.map {
			when {
				it.data !in datas -> it
				it.funcionarioId == pessoaA -> it.copy(funcionarioId = pessoaB)
				it.funcionarioId == pessoaB -> it.copy(funcionarioId = pessoaA)
				else -> it
			}
		}
		val problemas = listOf(pessoaA, pessoaB).flatMap { id ->
			val f = ctx.funcionarios[id] ?: return@flatMap emptyList()
			val antes = validador.doFuncionario(f, alocacoes, ctx).filter { it.bloqueia }.map { it.chave() }.toSet()
			validador.doFuncionario(f, novas, ctx).filter { it.bloqueia && it.chave() !in antes }
		}
		return Analise(novas, problemas)
	}

	private fun Violacao.chave() = Triple(regra, funcionarioId, data)
}
