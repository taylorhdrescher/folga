package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate

/**
 * Quantas pessoas cada função PRECISA e quantas TEM em cada fatia de 15
 * minutos do período.
 *
 * Por dentro são vetores de inteiros: posição = dia × 96 + fatia. Uma
 * fatia só conta como coberta se a pessoa trabalha a fatia inteira (quem
 * está no intervalo não está atendendo). Turno que passa da meia-noite
 * cobre as primeiras fatias do dia seguinte.
 */
class MapaCobertura private constructor(
	val periodo: Periodo,
	private val exigido: Map<Long, IntArray>,
	private val alocado: MutableMap<Long, IntArray>,
) {
	val funcoes: Set<Long> get() = exigido.keys + alocado.keys
	private val tamanho = periodo.totalDias * FATIAS_DIA

	fun exigido(funcao: Long, posicao: Int): Int = exigido[funcao]?.get(posicao) ?: 0

	fun alocado(funcao: Long, posicao: Int): Int = alocado[funcao]?.get(posicao) ?: 0

	/** Soma (sinal = +1) ou tira (sinal = -1) um turno do mapa. */
	fun registrar(alocacao: Alocacao, sinal: Int) {
		val vetor = alocado.getOrPut(alocacao.funcaoId) { IntArray(tamanho) }
		val base = periodo.indice(alocacao.data) * FATIAS_DIA
		for (fatia in fatiasDe(alocacao.turno)) {
			val p = base + fatia
			if (p in 0 until tamanho) vetor[p] += sinal
		}
	}

	/**
	 * Quanto um turno ajudaria (fatias que estão faltando gente) e quanto
	 * sobraria (fatias que já estão cheias), se fosse acrescentado.
	 */
	fun ganho(alocacao: Alocacao): Pair<Int, Int> {
		val base = periodo.indice(alocacao.data) * FATIAS_DIA
		var ajuda = 0
		var sobra = 0
		for (fatia in fatiasDe(alocacao.turno)) {
			val p = base + fatia
			if (p !in 0 until tamanho) continue
			if (alocado(alocacao.funcaoId, p) < exigido(alocacao.funcaoId, p)) ajuda++ else sobra++
		}
		return ajuda to sobra
	}

	/** Fatias-pessoa que faltam no período todo (ex.: 2 pessoas por 1 h = 8). */
	fun deficitTotal(): Int = funcoes.sumOf { f -> (0 until tamanho).sumOf { maxOf(0, exigido(f, it) - alocado(f, it)) } }

	fun exigidoTotal(): Int = exigido.values.sumOf { it.sum() }

	fun excessoTotal(): Int = funcoes.sumOf { f -> (0 until tamanho).sumOf { maxOf(0, alocado(f, it) - exigido(f, it)) } }

	/**
	 * Os buracos agrupados em faixas contínuas com a mesma falta, prontos
	 * para a tela: "10:00–12:00 falta 1" e "12:00–14:00 faltam 2".
	 */
	fun buracos(): List<Buraco> {
		val saida = mutableListOf<Buraco>()
		for (funcao in funcoes.sorted()) {
			for ((dia, data) in periodo.dias.withIndex()) {
				var inicio = 0
				var atual = 0
				for (fatia in 0..FATIAS_DIA) {
					val falta = if (fatia == FATIAS_DIA) 0 else {
						val p = dia * FATIAS_DIA + fatia
						maxOf(0, exigido(funcao, p) - alocado(funcao, p))
					}
					if (falta == atual) continue
					if (atual > 0) {
						val minutos = (fatia - inicio) * FATIA_MIN
						saida += Buraco(data, funcao, inicio * FATIA_MIN, fatia * FATIA_MIN, atual, minutos * atual)
					}
					inicio = fatia
					atual = falta
				}
			}
		}
		return saida
	}

	/** Resumo por hora (para o "mapa de calor" da tela): o mínimo de gente e o máximo exigido em cada hora. */
	fun porHora(funcao: Long, data: LocalDate): List<Pair<Int, Int>> {
		val base = periodo.indice(data) * FATIAS_DIA
		return (0 until 24).map { hora ->
			val fatias = (0 until 4).map { base + hora * 4 + it }
			fatias.minOf { alocado(funcao, it) } to fatias.maxOf { exigido(funcao, it) }
		}
	}

	fun copia(): MapaCobertura = MapaCobertura(periodo, exigido, alocado.mapValues { it.value.copyOf() }.toMutableMap())

	companion object {
		/** Monta o mapa com o que cada função precisa, já descontando os dias em que a empresa fecha. */
		fun para(ctx: Contexto, alocacoes: List<Alocacao> = emptyList()): MapaCobertura {
			val tamanho = ctx.periodo.totalDias * FATIAS_DIA
			val exigido = mutableMapOf<Long, IntArray>()
			for ((dia, data) in ctx.periodo.dias.withIndex()) {
				for (d in ctx.demandasDo(data)) {
					val vetor = exigido.getOrPut(d.funcaoId) { IntArray(tamanho) }
					for (fatia in d.inicioMin / FATIA_MIN until (d.fimMin + FATIA_MIN - 1) / FATIA_MIN) {
						vetor[dia * FATIAS_DIA + fatia] += d.quantidade
					}
				}
			}
			val mapa = MapaCobertura(ctx.periodo, exigido, mutableMapOf())
			// Turno do último dia da escala anterior que entra na madrugada do primeiro dia.
			(ctx.historico + alocacoes).forEach { mapa.registrar(it, +1) }
			return mapa
		}

		private val cacheFatias = java.util.concurrent.ConcurrentHashMap<Turno, IntArray>()

		/** As fatias inteiras que o turno trabalha, contadas da meia-noite do dia dele (podem passar de 95). */
		fun fatiasDe(turno: Turno): IntArray = cacheFatias.getOrPut(turno) {
			turno.trechos.flatMap { t ->
				val primeira = (t.inicio + FATIA_MIN - 1) / FATIA_MIN
				val ultima = t.fim / FATIA_MIN
				(primeira until ultima).toList()
			}.toIntArray()
		}
	}
}

/** "Sábado, das 12:00 às 14:00, faltam 2 na cozinha." */
data class Buraco(
	val data: LocalDate,
	val funcaoId: Long,
	val inicioMin: Int,
	val fimMin: Int,
	val faltam: Int,
	val pessoaMinutos: Int,
)
