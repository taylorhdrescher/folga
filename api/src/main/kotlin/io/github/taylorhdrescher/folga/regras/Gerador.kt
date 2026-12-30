package io.github.taylorhdrescher.folga.regras

import java.time.DayOfWeek
import kotlin.math.exp
import kotlin.math.pow
import kotlin.random.Random

/**
 * O gerador de escala.
 *
 * O problema: escolher, para cada pessoa e cada dia, "folga" ou um dos
 * modelos de turno numa das funções dela, de modo que
 * - NENHUMA regra que bloqueia seja quebrada (regras duras), e
 * - a cobertura seja a melhor possível, com o mínimo de custo e de
 *   injustiça (regras leves, que viram uma pontuação).
 *
 * Testar todas as combinações é impossível (14 pessoas × 28 dias × 6
 * opções dá mais combinações que átomos no universo). Então fazemos como
 * um gerente experiente faria, em duas fases:
 *
 * 1. CONSTRUÇÃO GULOSA: começa pelos dias que mais precisam de gente e,
 *    em cada dia, vai colocando o turno que mais tapa buraco, sempre
 *    perguntando ao [Validador] se pode.
 * 2. MELHORIA (recozimento simulado, "simulated annealing"): faz milhares
 *    de pequenas mudanças aleatórias (tirar, trocar ou mover um turno) e
 *    fica com a mudança se a pontuação melhora. No começo aceita, de vez em
 *    quando, uma mudança um pouco pior, para não ficar preso numa solução
 *    "boa o bastante"; com o tempo fica exigente.
 *
 * A semente aleatória é fixa: a mesma entrada gera sempre a mesma escala
 * (os testes dependem disso).
 */
class Gerador(
	private val validador: Validador = Validador(),
	private val config: Config = Config(),
) {

	data class Config(
		val semente: Long = 42,
		val iteracoes: Int = 30_000,
		val tempoMaximoMs: Long = 5_000,
	)

	data class Resultado(
		val alocacoes: List<Alocacao>,
		val validacao: Validador.Resultado,
		val nota: Avaliacao.Nota,
		val diagnosticos: List<Diagnostico.Explicacao>,
		val iteracoes: Int,
		val milissegundos: Long,
	)

	// Pesos da pontuação (quanto menor, melhor). Faltar gente pesa muito
	// mais que qualquer outra coisa: a loja precisa funcionar.
	private companion object {
		const val PESO_FALTA = 100
		const val PESO_SOBRA = 2
		const val PESO_DOMINGO = 6
		const val PESO_PREFERENCIA = 8
		const val PESO_ALERTA = 50
	}

	fun gerar(
		ctx: Contexto,
		modelos: List<Turno>,
		iniciais: List<Alocacao> = emptyList(),
		livres: Set<Long> = ctx.funcionarios.keys,
		iteracoes: Int = config.iteracoes,
	): Resultado {
		val inicioMs = System.currentTimeMillis()
		val estado = Estado(ctx, iniciais)
		val random = Random(config.semente)
		val pessoasLivres = ctx.funcionarios.values.filter { it.id in livres && it.funcoes.isNotEmpty() }.sortedBy { it.id }

		if (modelos.isNotEmpty() && pessoasLivres.isNotEmpty()) {
			construir(estado, pessoasLivres, modelos)
			val feitas = melhorar(estado, pessoasLivres, modelos, random, iteracoes, inicioMs)
			return finalizar(estado, modelos, feitas, inicioMs)
		}
		return finalizar(estado, modelos, 0, inicioMs)
	}

	// ------------------------------------------------------------------
	// Fase 1: construção gulosa
	// ------------------------------------------------------------------

	private fun construir(estado: Estado, pessoas: List<Funcionario>, modelos: List<Turno>) {
		val ctx = estado.ctx
		val exigidoPorDia = ctx.periodo.dias.map { data -> ctx.demandasDo(data).sumOf { (it.fimMin - it.inicioMin) * it.quantidade } }
		// Primeiro os dias que mais precisam de gente (normalmente o fim de semana).
		val ordem = ctx.periodo.dias.indices.sortedWith(compareByDescending<Int> { exigidoPorDia[it] }.thenBy { it })

		for (dia in ordem) {
			val data = ctx.periodo.dias[dia]
			val funcoesDoDia = ctx.demandasDo(data).map { it.funcaoId }.toSet()
			if (funcoesDoDia.isEmpty()) continue
			while (true) {
				val candidatos = mutableListOf<Pair<Int, Alocacao>>()
				for (f in pessoas) {
					if (estado.turnoDe(f.id, dia) != null || f.ausenteEm(data) != null) continue
					val uso = estado.usoNaSemana(f, ctx.periodo.semanaDe(data))
					val preferida = data.dayOfWeek in f.folgasPreferidas
					for (funcao in f.funcoes) {
						if (funcao !in funcoesDoDia) continue
						for (modelo in modelos) {
							val a = Alocacao(f.id, data, funcao, modelo)
							val (ajuda, sobra) = estado.mapa.ganho(a)
							if (ajuda == 0) continue
							val prioridade = ajuda * 10 - sobra * 3 - (uso * 40).toInt() - (if (preferida) 25 else 0)
							candidatos += prioridade to a
						}
					}
				}
				if (candidatos.isEmpty()) break
				candidatos.sortByDescending { it.first }
				val escolhido = candidatos.asSequence().take(80).map { it.second }.firstOrNull { estado.cabe(it) } ?: break
				estado.colocar(escolhido)
			}
		}
	}

	// ------------------------------------------------------------------
	// Fase 2: melhoria por recozimento simulado
	// ------------------------------------------------------------------

	private fun melhorar(
		estado: Estado,
		pessoas: List<Funcionario>,
		modelos: List<Turno>,
		random: Random,
		iteracoes: Int,
		inicioMs: Long,
	): Int {
		val ctx = estado.ctx
		val dias = ctx.periodo.totalDias
		val temperaturaInicial = 60.0
		val temperaturaFinal = 0.5
		var feitas = 0
		for (i in 0 until iteracoes) {
			if (i % 1000 == 0 && System.currentTimeMillis() - inicioMs > config.tempoMaximoMs) break
			feitas++
			val temperatura = temperaturaInicial * (temperaturaFinal / temperaturaInicial).pow(i.toDouble() / iteracoes)
			val f = pessoas[random.nextInt(pessoas.size)]
			val dia = random.nextInt(dias)
			val data = ctx.periodo.dias[dia]
			val atual = estado.turnoDe(f.id, dia)

			val mudanca: Mudanca = when (random.nextInt(10)) {
				// Tirar, pôr ou trocar o turno de uma pessoa num dia.
				in 0..3 -> {
					if (f.ausenteEm(data) != null) continue
					val novo = if (atual != null && random.nextInt(3) == 0) null else {
						Alocacao(f.id, data, f.funcoes.random(random), modelos[random.nextInt(modelos.size)])
					}
					Mudanca(listOfNotNull(atual), listOfNotNull(novo))
				}
				// Mover o turno para outro dia livre da mesma semana (muda a folga de lugar).
				in 4..6 -> {
					if (atual == null) continue
					val semana = dia / 7
					val destino = semana * 7 + random.nextInt(7)
					val dataDestino = ctx.periodo.dias[destino]
					if (estado.turnoDe(f.id, destino) != null || f.ausenteEm(dataDestino) != null) continue
					Mudanca(listOf(atual), listOf(atual.copy(data = dataDestino)))
				}
				// Duas pessoas trocam o que fazem no mesmo dia.
				else -> {
					val g = pessoas[random.nextInt(pessoas.size)]
					if (g.id == f.id) continue
					val outro = estado.turnoDe(g.id, dia)
					if (atual == null && outro == null) continue
					if (atual != null && (atual.funcaoId !in g.funcoes || g.ausenteEm(data) != null)) continue
					if (outro != null && (outro.funcaoId !in f.funcoes || f.ausenteEm(data) != null)) continue
					Mudanca(
						listOfNotNull(atual, outro),
						listOfNotNull(atual?.copy(funcionarioId = g.id), outro?.copy(funcionarioId = f.id)),
					)
				}
			}
			estado.tentar(mudanca) { delta -> delta <= 0 || random.nextDouble() < exp(-delta / temperatura) }
		}
		return feitas
	}

	private fun finalizar(estado: Estado, modelos: List<Turno>, iteracoes: Int, inicioMs: Long): Resultado {
		val ctx = estado.ctx
		val alocacoes = estado.todas()
		val validacao = validador.validar(alocacoes, ctx)
		val diagnosticos = Diagnostico.explicar(validacao.mapa.buracos(), alocacoes, ctx, modelos, validador)
		return Resultado(alocacoes, validacao, Avaliacao.nota(alocacoes, ctx, validacao), diagnosticos, iteracoes, System.currentTimeMillis() - inicioMs)
	}

	// ------------------------------------------------------------------
	// O estado da busca: o plano de cada pessoa e o mapa de cobertura
	// ------------------------------------------------------------------

	private class Mudanca(val sai: List<Alocacao>, val entra: List<Alocacao>)

	private inner class Estado(val ctx: Contexto, iniciais: List<Alocacao>) {
		private val dias = ctx.periodo.totalDias
		private val plano = ctx.funcionarios.keys.associateWith { arrayOfNulls<Alocacao>(dias) }
		val mapa = MapaCobertura.para(ctx)
		private val penalidade = mutableMapOf<Long, Int>()

		init {
			for (a in iniciais) {
				if (!ctx.periodo.contem(a.data)) continue
				val linha = plano[a.funcionarioId] ?: continue
				val dia = ctx.periodo.indice(a.data)
				if (linha[dia] == null) {
					linha[dia] = a
					mapa.registrar(a, +1)
				}
			}
			for (f in ctx.funcionarios.values) penalidade[f.id] = avaliar(f, turnosDe(f.id)) ?: 0
		}

		fun turnoDe(id: Long, dia: Int): Alocacao? = plano[id]?.get(dia)

		fun turnosDe(id: Long): List<Alocacao> = plano[id]?.filterNotNull().orEmpty()

		fun todas(): List<Alocacao> = plano.values.flatMap { it.filterNotNull() }.sortedWith(compareBy({ it.data }, { it.funcionarioId }))

		fun domingos(id: Long): Int = turnosDe(id).count { it.data.dayOfWeek == DayOfWeek.SUNDAY }

		/** Quanto da carga da semana a pessoa já usa (0 = nada, 1 = cheia). */
		fun usoNaSemana(f: Funcionario, semana: Int): Double {
			val carga = f.cargaEfetivaMin(ctx.regimeDaSemana(semana)).coerceAtLeast(1)
			val usado = turnosDe(f.id).filter { ctx.periodo.semanaDe(it.data) == semana }.sumOf { CalculoHoras.computadoMin(it.turno) }
			return usado.toDouble() / carga
		}

		/** O turno pode entrar sem quebrar nenhuma regra dura? */
		fun cabe(a: Alocacao): Boolean {
			val f = ctx.funcionarios.getValue(a.funcionarioId)
			return avaliar(f, turnosDe(f.id) + a) != null
		}

		fun colocar(a: Alocacao) {
			val f = ctx.funcionarios.getValue(a.funcionarioId)
			plano.getValue(f.id)[ctx.periodo.indice(a.data)] = a
			mapa.registrar(a, +1)
			penalidade[f.id] = avaliar(f, turnosDe(f.id)) ?: 0
		}

		/**
		 * Aplica a mudança se as regras duras deixarem e se [aceitar] topar
		 * a variação de pontuação. Se não, desfaz tudo.
		 */
		fun tentar(m: Mudanca, aceitar: (Int) -> Boolean) {
			val afetados = (m.sai + m.entra).map { it.funcionarioId }.toSet()
			val domingosAntes = afetados.sumOf { domingos(it).let { d -> d * d } }
			val coberturaAntes = custoCobertura(m)

			for (a in m.sai) {
				plano.getValue(a.funcionarioId)[ctx.periodo.indice(a.data)] = null
				mapa.registrar(a, -1)
			}
			for (a in m.entra) {
				plano.getValue(a.funcionarioId)[ctx.periodo.indice(a.data)] = a
				mapa.registrar(a, +1)
			}

			val novas = afetados.associateWith { avaliar(ctx.funcionarios.getValue(it), turnosDe(it)) }
			val viavel = novas.values.all { it != null }
			if (viavel) {
				val delta = (custoCobertura(m) - coberturaAntes) +
					PESO_DOMINGO * (afetados.sumOf { domingos(it).let { d -> d * d } } - domingosAntes) +
					afetados.sumOf { novas.getValue(it)!! - penalidade.getValue(it) }
				if (aceitar(delta)) {
					novas.forEach { (id, p) -> penalidade[id] = p!! }
					return
				}
			}
			// Desfaz.
			for (a in m.entra) {
				plano.getValue(a.funcionarioId)[ctx.periodo.indice(a.data)] = null
				mapa.registrar(a, -1)
			}
			for (a in m.sai) {
				plano.getValue(a.funcionarioId)[ctx.periodo.indice(a.data)] = a
				mapa.registrar(a, +1)
			}
		}

		/** Falta e sobra de gente só nas fatias que a mudança mexe (rápido). */
		private fun custoCobertura(m: Mudanca): Int {
			val posicoes = HashSet<Long>()
			for (a in m.sai + m.entra) {
				val base = ctx.periodo.indice(a.data) * FATIAS_DIA
				for (fatia in MapaCobertura.fatiasDe(a.turno)) posicoes += a.funcaoId * 1_000_000L + base + fatia
			}
			val limite = ctx.periodo.totalDias * FATIAS_DIA
			var custo = 0
			for (chave in posicoes) {
				val funcao = chave / 1_000_000L
				val p = (chave % 1_000_000L).toInt()
				if (p >= limite) continue
				val falta = mapa.exigido(funcao, p) - mapa.alocado(funcao, p)
				custo += if (falta > 0) PESO_FALTA * falta else PESO_SOBRA * -falta
			}
			return custo
		}

		/**
		 * Nulo se o plano quebra uma regra dura; senão, a penalidade leve:
		 * alertas (feriado em dobro, sem domingo...) e folgas preferidas
		 * não atendidas.
		 */
		fun avaliar(f: Funcionario, turnos: List<Alocacao>): Int? {
			val violacoes = validador.doFuncionario(f, turnos, ctx)
			var pena = 0
			for (v in violacoes) {
				when {
					v.bloqueia -> return null
					v.regra == CodigoRegra.HORA_EXTRA && !ctx.politica.permitirHoraExtra -> return null
					v.regra == CodigoRegra.CONTRATO_ACIMA_DO_TETO -> Unit
					else -> pena += PESO_ALERTA
				}
			}
			pena += PESO_PREFERENCIA * turnos.count { it.data.dayOfWeek in f.folgasPreferidas }
			return pena
		}
	}
}

/**
 * "Por que esse horário ficou descoberto?" Para cada buraco, olha cada
 * pessoa da função e diz o que a impede de cobrir.
 */
object Diagnostico {

	data class Explicacao(
		val buraco: Buraco,
		val pessoasNaFuncao: Int,
		val ausentes: Int,
		val jaTrabalhamNoDia: Int,
		val semHorasNaSemana: Int,
		val semFolgaSobrando: Int,
		val outrasRegras: Int,
	) {
		val resumo: String
			get() {
				if (pessoasNaFuncao == 0) return "Ninguém da equipe faz essa função."
				val partes = listOfNotNull(
					ausentes.takeIf { it > 0 }?.let { "$it ausente(s)" },
					jaTrabalhamNoDia.takeIf { it > 0 }?.let { "$it já em outro horário do dia" },
					semHorasNaSemana.takeIf { it > 0 }?.let { "$it sem horas sobrando na semana" },
					semFolgaSobrando.takeIf { it > 0 }?.let { "$it precisam das folgas da semana" },
					outrasRegras.takeIf { it > 0 }?.let { "$it barrada(s) por descanso ou domingos" },
				)
				return "$pessoasNaFuncao pessoa(s) fazem essa função: ${partes.joinToString(", ")}."
			}
	}

	fun explicar(
		buracos: List<Buraco>,
		alocacoes: List<Alocacao>,
		ctx: Contexto,
		modelos: List<Turno>,
		validador: Validador,
	): List<Explicacao> {
		val porPessoa = alocacoes.groupBy { it.funcionarioId }
		return buracos.map { b ->
			val pessoas = ctx.funcionarios.values.filter { b.funcaoId in it.funcoes }
			var ausentes = 0
			var noDia = 0
			var semHoras = 0
			var semFolga = 0
			var outras = 0
			for (f in pessoas) {
				val turnos = porPessoa[f.id].orEmpty()
				when {
					f.ausenteEm(b.data) != null -> ausentes++
					turnos.any { it.data == b.data } -> noDia++
					else -> {
						val semana = ctx.periodo.semanaDe(b.data)
						val diasNaSemana = turnos.count { ctx.periodo.semanaDe(it.data) == semana }
						val horas = turnos.filter { ctx.periodo.semanaDe(it.data) == semana }.sumOf { CalculoHoras.computadoMin(it.turno) }
						val menorModelo = modelos.minOfOrNull { CalculoHoras.computadoMin(it) } ?: 0
						when {
							diasNaSemana >= 7 - ctx.regimeDaSemana(semana).folgasSemanais -> semFolga++
							horas + menorModelo > f.cargaEfetivaMin(ctx.regimeDaSemana(semana)) -> semHoras++
							else -> outras++
						}
					}
				}
			}
			Explicacao(b, pessoas.size, ausentes, noDia, semHoras, semFolga, outras)
		}
	}
}
