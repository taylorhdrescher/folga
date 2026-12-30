package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate

/**
 * Um regime de jornada: o teto semanal de horas e quantas folgas por semana.
 *
 * [conferido] diz se a data já foi conferida no texto oficial. As
 * reportagens sobre a EC 141/2026 trazem datas diferentes para a primeira
 * etapa (15, 16 ou 17/12/2026); a tabela usa 16/12 e avisa na tela.
 */
data class RegimeJornada(
	val desde: LocalDate,
	val tetoSemanalMin: Int,
	val folgasSemanais: Int,
	val nome: String,
	val fonte: String,
	val conferido: Boolean,
) {
	val tetoHoras: Int get() = tetoSemanalMin / 60
}

/**
 * A linha do tempo da jornada no Brasil. Quando o governo confirmar ou
 * mudar uma data, muda uma linha aqui (e o teste da tabela).
 *
 * Fonte: Constituição, art. 7º, XIII e XV, com a redação da Emenda
 * Constitucional 141/2026 (promulgada em 16/10/2026): 42 h dois meses
 * depois da publicação e 40 h um ano depois disso, com dois dias de
 * repouso semanal remunerado.
 */
object TabelaJornada {

	val REGIMES: List<RegimeJornada> = listOf(
		RegimeJornada(
			desde = LocalDate.of(1988, 10, 5),
			tetoSemanalMin = 44 * 60,
			folgasSemanais = 1,
			nome = "6x1 · 44 h",
			fonte = "Constituição de 1988, art. 7º, XIII e XV (redação original)",
			conferido = true,
		),
		RegimeJornada(
			desde = LocalDate.of(2026, 12, 16),
			tetoSemanalMin = 42 * 60,
			folgasSemanais = 2,
			nome = "5x2 · 42 h",
			fonte = "EC 141/2026, 1ª etapa: 2 meses após a publicação (data a confirmar no DOU)",
			conferido = false,
		),
		RegimeJornada(
			desde = LocalDate.of(2027, 12, 16),
			tetoSemanalMin = 40 * 60,
			folgasSemanais = 2,
			nome = "5x2 · 40 h",
			fonte = "EC 141/2026, 2ª etapa: 1 ano após a 1ª etapa (data a confirmar no DOU)",
			conferido = false,
		),
	)

	fun vigenteEm(data: LocalDate): RegimeJornada = REGIMES.last { !it.desde.isAfter(data) }

	/** O próximo regime depois de [data], se houver (para a contagem regressiva). */
	fun proximoDepois(data: LocalDate): RegimeJornada? = REGIMES.firstOrNull { it.desde.isAfter(data) }

	/**
	 * Divisor do salário-hora: carga semanal ÷ 6 dias × 30 dias, que dá
	 * carga × 5. 44 h → 220, 42 h → 210, 40 h → 200.
	 */
	fun divisor(cargaSemanalMin: Int): Int = cargaSemanalMin * 5 / 60
}
