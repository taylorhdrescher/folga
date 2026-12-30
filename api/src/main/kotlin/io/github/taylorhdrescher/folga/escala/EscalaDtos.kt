package io.github.taylorhdrescher.folga.escala

import io.github.taylorhdrescher.folga.comum.Horas
import io.github.taylorhdrescher.folga.comum.regra
import io.github.taylorhdrescher.folga.empresa.RegimeSaida
import io.github.taylorhdrescher.folga.operacao.Funcao
import io.github.taylorhdrescher.folga.operacao.ModeloSaida
import io.github.taylorhdrescher.folga.regras.Alocacao
import io.github.taylorhdrescher.folga.regras.CalculoHoras
import io.github.taylorhdrescher.folga.regras.CodigoRegra
import io.github.taylorhdrescher.folga.regras.Gravidade
import io.github.taylorhdrescher.folga.regras.Turno
import io.github.taylorhdrescher.folga.regras.Violacao
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import java.time.Instant
import java.time.LocalDate

private const val HORA = "^([01]\\d|2[0-3]):[0-5]\\d$"

// ---------------------------------------------------------------------
// Entradas
// ---------------------------------------------------------------------

data class GerarEntrada(
	@field:NotNull val inicio: LocalDate,
	@field:Min(1) @field:Max(6) val semanas: Int = 4,
)

data class TurnoEntrada(
	@field:NotNull val funcaoId: Long,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val inicio: String,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val fim: String,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val intervaloInicio: String? = null,
	@field:Min(0) @field:Max(300) val intervaloMin: Int = 0,
) {
	fun turno(): Turno = regra {
		Turno(Horas.ler(inicio, "Início"), Horas.ler(fim, "Fim"), intervaloInicio?.takeIf { it.isNotBlank() }?.let { Horas.ler(it, "Intervalo") }, intervaloMin)
	}
}

/** Pôr (turno preenchido) ou tirar (turno nulo) o turno de uma pessoa num dia. */
data class MudancaEntrada(
	@field:NotNull val funcionarioId: Long,
	@field:NotNull val data: LocalDate,
	@field:Valid val turno: TurnoEntrada? = null,
)

data class AlteracaoEntrada(
	@field:Size(min = 1, max = 60, message = "Mande de 1 a 60 mudanças por vez.") val mudancas: List<@Valid MudancaEntrada>,
	/** true = só confere (para o arrastar e soltar); false = salva. */
	val simular: Boolean = false,
)

data class SimulacaoEntrada(val inicio: LocalDate? = null)

// ---------------------------------------------------------------------
// Saídas
// ---------------------------------------------------------------------

data class EscalaResumo(
	val id: Long, val inicio: LocalDate, val fim: LocalDate, val semanas: Int, val versao: Int, val status: StatusEscala,
	val nota: Int?, val motivo: String?, val criadaEm: Instant, val criadaPor: String, val publicadaEm: Instant?, val publicadaPor: String?,
) {
	companion object {
		fun de(e: EscalaLinha) = EscalaResumo(e.id, e.inicio, e.fim, e.semanas, e.versao, e.status, e.nota, e.motivo, e.criadaEm, e.criadaPor, e.publicadaEm, e.publicadaPor)
	}
}

data class AusenciaCurta(val rotulo: String, val inicio: LocalDate, val fim: LocalDate)

data class PessoaNaEscala(
	val id: Long,
	val nome: String,
	val funcoes: Set<Long>,
	val cargaSemanalMin: Int,
	val cargaEfetivaMin: Int,
	val menorDeIdade: Boolean,
	val aprendiz: Boolean,
	val folgasPreferidas: List<Int>,
	val ausencias: List<AusenciaCurta>,
	/** Minutos computados (com hora noturna reduzida) em cada semana do período. */
	val minutosPorSemana: List<Int>,
	val extrasMin: Int,
	val domingos: Int,
)

data class TurnoSaida(
	val funcionarioId: Long, val data: LocalDate, val funcaoId: Long,
	val inicio: String, val fim: String, val intervaloInicio: String?, val intervaloMin: Int,
	val trabalhadoMin: Int, val noturnoMin: Int,
) {
	companion object {
		fun de(a: Alocacao) = TurnoSaida(
			a.funcionarioId, a.data, a.funcaoId, Horas.texto(a.turno.inicio), Horas.texto(a.turno.fim),
			a.turno.intervaloInicio?.let(Horas::texto), a.turno.intervaloMin, a.turno.trabalhadoMin, CalculoHoras.noturnoRealMin(a.turno),
		)
	}
}

data class DiaSaida(val data: LocalDate, val feriado: String?, val fechado: Boolean)

data class ViolacaoSaida(
	val regra: CodigoRegra, val titulo: String, val baseLegal: String, val gravidade: Gravidade,
	val mensagem: String, val funcionarioId: Long?, val data: LocalDate?, val funcaoId: Long?,
) {
	companion object {
		fun de(v: Violacao) = ViolacaoSaida(v.regra, v.regra.titulo, v.regra.baseLegal, v.gravidade, v.mensagem, v.funcionarioId, v.data, v.funcaoId)
	}
}

/** Por hora do dia: [quantas pessoas há, quantas precisa]. */
data class CoberturaDia(val funcaoId: Long, val data: LocalDate, val horas: List<List<Int>>)

data class DiagnosticoSaida(val data: LocalDate, val funcaoId: Long, val inicio: String, val fim: String, val faltam: Int, val resumo: String)

data class NotaSaida(
	val pontos: Int, val coberturaPercentual: Double, val justicaDomingos: Double,
	val preferenciasAtendidas: Int, val preferenciasTotal: Int, val horasExtrasMin: Int,
)

data class EscalaDetalhe(
	val escala: EscalaResumo,
	val regime: RegimeSaida,
	val funcoes: List<Funcao>,
	val modelos: List<ModeloSaida>,
	val pessoas: List<PessoaNaEscala>,
	val dias: List<DiaSaida>,
	val turnos: List<TurnoSaida>,
	val violacoes: List<ViolacaoSaida>,
	val cobertura: List<CoberturaDia>,
	val diagnosticos: List<DiagnosticoSaida>,
	val nota: NotaSaida,
	val podePublicar: Boolean,
	val editavel: Boolean,
	val versoes: List<EscalaResumo>,
)

data class AlteracaoSimulada(
	val novas: List<ViolacaoSaida>,
	val resolvidas: Int,
	val bloqueiosDepois: Int,
	val coberturaAntes: Double,
	val coberturaDepois: Double,
)

data class CustoPessoaSaida(
	val funcionarioId: Long, val nome: String, val salarioCentavos: Long, val divisor: Int, val valorHoraCentavos: Long,
	val extraMin: Int, val extraCentavos: Long, val noturnoMin: Int, val noturnoCentavos: Long, val feriadoMin: Int, val feriadoCentavos: Long,
)

data class CustosSaida(
	val pessoas: List<CustoPessoaSaida>,
	val folhaMensalCentavos: Long,
	val adicionaisMensaisCentavos: Long,
	val totalMensalCentavos: Long,
	val custoPorHoraCentavos: Long,
	val aviso: String,
)

data class SugestaoSaida(
	val funcaoId: Long, val funcao: String, val cargaSemanalMin: Int, val buracoMin: Int, val cobertoMin: Int,
	val percentual: Int, val salarioEstimadoCentavos: Long, val turnos: List<TurnoSaida>,
)

data class CenarioSaida(
	val regime: RegimeSaida,
	val capacidadeSemanalMin: Int,
	val necessidadeSemanalMin: Int,
	val coberturaPercentual: Double,
	val buracoSemanalMin: Int,
	val horasExtrasMin: Int,
	val folhaMensalCentavos: Long,
	val adicionaisMensaisCentavos: Long,
	val contratacaoMensalCentavos: Long,
	val totalMensalCentavos: Long,
	val valorHoraMedioCentavos: Long,
	val sugestoes: List<SugestaoSaida>,
	val bloqueios: Int,
)

data class SimulacaoSaida(val inicio: LocalDate, val semanas: Int, val cenarios: List<CenarioSaida>, val aviso: String)
