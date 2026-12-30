package io.github.taylorhdrescher.folga.regras

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/*
 * O "vocabulário" das regras: classes simples, sem banco e sem Spring.
 * O resto da aplicação converte o que está salvo no banco para estas
 * classes antes de chamar o validador ou o gerador.
 */

enum class TipoAusencia(val rotulo: String) {
	FERIAS("Férias"),
	ATESTADO("Atestado médico"),
	LICENCA_PATERNIDADE("Licença-paternidade"),
	LICENCA_MATERNIDADE("Licença-maternidade"),
	OUTRA("Outra ausência"),
}

data class Ausencia(val tipo: TipoAusencia, val inicio: LocalDate, val fim: LocalDate) {
	init {
		require(!fim.isBefore(inicio)) { "A ausência termina antes de começar." }
	}

	fun cobre(data: LocalDate): Boolean = !data.isBefore(inicio) && !data.isAfter(fim)
}

/**
 * Quem trabalha. A carga semanal é a do CONTRATO, em minutos (42 h = 2520).
 * Se ela passar do teto da lei, vale o teto (ver [cargaEfetivaMin]) e o
 * salário continua o mesmo: a EC 141/2026 proíbe reduzir salário.
 */
data class Funcionario(
	val id: Long,
	val nome: String,
	val funcoes: Set<Long>,
	val cargaSemanalMin: Int,
	val salarioCentavos: Long = 0,
	val menorDeIdade: Boolean = false,
	val aprendiz: Boolean = false,
	val folgasPreferidas: Set<DayOfWeek> = emptySet(),
	val ausencias: List<Ausencia> = emptyList(),
) {
	fun ausenteEm(data: LocalDate): Ausencia? = ausencias.firstOrNull { it.cobre(data) }

	fun cargaEfetivaMin(regime: RegimeJornada): Int = minOf(cargaSemanalMin, regime.tetoSemanalMin)
}

/** Um turno de uma pessoa num dia, numa função (caixa, cozinha...). */
data class Alocacao(
	val funcionarioId: Long,
	val data: LocalDate,
	val funcaoId: Long,
	val turno: Turno,
) {
	val inicio get() = turno.inicioEm(data)
	val fim get() = turno.fimEm(data)
}

/** Dia da semana para a cobertura; feriado tem a sua própria. */
enum class DiaCobertura(val rotulo: String) {
	SEG("Segunda"), TER("Terça"), QUA("Quarta"), QUI("Quinta"), SEX("Sexta"), SAB("Sábado"), DOM("Domingo"),
	FERIADO("Feriado");

	companion object {
		fun de(dia: DayOfWeek): DiaCobertura = entries[dia.value - 1]
	}
}

/**
 * Cobertura mínima: "no sábado, das 11:00 às 15:00, preciso de 3 pessoas
 * na cozinha". Fim 00:00 quer dizer meia-noite (fim do dia).
 */
data class Demanda(
	val funcaoId: Long,
	val dia: DiaCobertura,
	val inicio: LocalTime,
	val fim: LocalTime,
	val quantidade: Int,
) {
	val inicioMin: Int get() = inicio.emMinutos()
	val fimMin: Int get() = if (fim == LocalTime.MIDNIGHT) MINUTOS_DIA else fim.emMinutos()

	init {
		require(quantidade in 1..99) { "A quantidade precisa ser de 1 a 99 pessoas." }
		require(fimMin > inicioMin) { "A faixa de horário termina antes de começar." }
	}
}

/** Escolhas da empresa que mudam as regras. */
data class Politica(
	/** Comércio: domingo de folga a cada 3 semanas (Lei 10.101/2000). */
	val comercio: Boolean = true,
	/** Acordo de compensação: até 10 h no dia sem virar hora extra (CLT art. 59, §2º). */
	val acordoCompensacao: Boolean = false,
	/** A convenção coletiva autoriza trabalhar em feriado (comércio). */
	val convencaoPermiteFeriado: Boolean = false,
	/** A empresa abre nos feriados (usa a cobertura de "Feriado"). */
	val abreEmFeriados: Boolean = true,
	/** O gerador pode planejar hora extra? Por padrão, não. */
	val permitirHoraExtra: Boolean = false,
) {
	/** Até quanto o dia pode ir sem que o excedente vire hora extra. */
	val limiteDiarioNormalMin: Int get() = if (acordoCompensacao) 600 else 480
}

/**
 * Tudo o que as regras precisam saber para conferir uma escala.
 *
 * [historico] são os turnos dos últimos dias ANTES do período (da escala
 * anterior): sem eles, uma pessoa que trabalhou de terça a domingo e
 * começa a escala nova trabalhando segunda passaria despercebida.
 */
data class Contexto(
	val periodo: Periodo,
	val funcionarios: Map<Long, Funcionario>,
	val demandas: List<Demanda> = emptyList(),
	val feriados: Map<LocalDate, String> = emptyMap(),
	val politica: Politica = Politica(),
	val historico: List<Alocacao> = emptyList(),
	/** Para simular outro regime (ex.: "e se já fosse 40 h?"). Nulo = a tabela da lei. */
	val regimeFixo: RegimeJornada? = null,
) {
	/**
	 * O regime de uma semana. A semana que contém a data de virada já segue
	 * o regime novo (leitura conservadora: protege o funcionário).
	 */
	fun regimeDaSemana(semana: Int): RegimeJornada =
		regimeFixo ?: TabelaJornada.vigenteEm(periodo.inicioDaSemana(semana).plusDays(6))

	fun regimeDoPeriodo(): RegimeJornada = regimeDaSemana(periodo.semanas - 1)

	fun ehFeriado(data: LocalDate): Boolean = data in feriados

	/** Qual cobertura vale num dia: a do dia da semana, a de feriado, ou nenhuma (fechado). */
	fun demandasDo(data: LocalDate): List<Demanda> {
		if (ehFeriado(data)) {
			if (!politica.abreEmFeriados) return emptyList()
			val deFeriado = demandas.filter { it.dia == DiaCobertura.FERIADO }
			// Sem cobertura própria de feriado, o feriado funciona como domingo.
			return deFeriado.ifEmpty { demandas.filter { it.dia == DiaCobertura.DOM } }
		}
		val dia = DiaCobertura.de(data.dayOfWeek)
		return demandas.filter { it.dia == dia }
	}
}
