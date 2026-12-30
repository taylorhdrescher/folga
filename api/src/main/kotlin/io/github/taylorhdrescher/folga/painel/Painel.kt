package io.github.taylorhdrescher.folga.painel

import io.github.taylorhdrescher.folga.empresa.RegimeSaida
import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.github.taylorhdrescher.folga.empresa.regimeSaida
import io.github.taylorhdrescher.folga.equipe.EquipeRepositorio
import io.github.taylorhdrescher.folga.escala.EscalaRepositorio
import io.github.taylorhdrescher.folga.escala.EscalaResumo
import io.github.taylorhdrescher.folga.escala.StatusEscala
import io.github.taylorhdrescher.folga.operacao.OperacaoRepositorio
import io.github.taylorhdrescher.folga.regras.LicencaPaternidade
import io.github.taylorhdrescher.folga.regras.TabelaJornada
import io.github.taylorhdrescher.folga.regras.TipoAusencia
import io.github.taylorhdrescher.folga.regras.curta
import io.github.taylorhdrescher.folga.trocas.TrocaService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class NivelAviso { URGENTE, ATENCAO, INFO }

data class Aviso(val nivel: NivelAviso, val titulo: String, val detalhe: String, val acao: String?)

data class ContratoAcima(val funcionarioId: Long, val nome: String, val cargaSemanalMin: Int, val tetoMin: Int)

data class Transicao(
	val proximo: RegimeSaida,
	val dias: Long,
	/** Quem tem contrato acima do teto que vem (precisa ajustar sem cortar salário). */
	val contratosAcima: List<ContratoAcima>,
)

data class PainelSaida(
	val hoje: LocalDate,
	val regimeAtual: RegimeSaida,
	val transicao: Transicao?,
	val contratosAcimaHoje: List<ContratoAcima>,
	val equipeAtiva: Int,
	val semLink: Int,
	val escalaAtual: EscalaResumo?,
	val proxima: EscalaResumo?,
	val rascunhos: List<EscalaResumo>,
	val trocasParaDecidir: Int,
	val ausentesHoje: List<String>,
	val avisos: List<Aviso>,
	val configurado: Configuracao,
)

/** Passo a passo do começo: o site mostra o que falta. */
data class Configuracao(val funcoes: Boolean, val turnos: Boolean, val cobertura: Boolean, val equipe: Boolean, val escala: Boolean)

@Service
class PainelService(
	private val equipe: EquipeRepositorio,
	private val escalas: EscalaRepositorio,
	private val operacao: OperacaoRepositorio,
	private val trocas: TrocaService,
	private val relogio: Clock,
) {
	fun montar(eu: UsuarioLogado): PainelSaida {
		val hoje = LocalDate.now(relogio)
		val empresa = eu.empresaId
		val regime = TabelaJornada.vigenteEm(hoje)
		val proximo = TabelaJornada.proximoDepois(hoje)
		val pessoas = equipe.listar(empresa, incluirInativos = false)
		val ausencias = equipe.ausencias(empresa)
		val vivas = escalas.vivas(empresa)
		val atual = vivas.firstOrNull { it.status == StatusEscala.PUBLICADA && it.periodo.contem(hoje) }
		val futuras = vivas.filter { it.inicio.isAfter(hoje) }
		val proxima = futuras.firstOrNull { it.status == StatusEscala.PUBLICADA }
		val rascunhos = vivas.filter { it.status == StatusEscala.RASCUNHO }
		val paraDecidir = trocas.pendentesGerencia(empresa)
		val nomes = pessoas.associate { it.id to it.nome }

		fun acima(teto: Int) = pessoas.filter { it.cargaSemanalMin > teto }.map { ContratoAcima(it.id, it.nome, it.cargaSemanalMin, teto) }
		val acimaHoje = acima(regime.tetoSemanalMin)

		val avisos = buildList {
			if (acimaHoje.isNotEmpty()) {
				add(
					Aviso(
						NivelAviso.URGENTE,
						"${acimaHoje.size} contrato(s) acima de ${regime.tetoHoras} h",
						"Desde ${regime.desde.dayOfMonth}/${regime.desde.monthValue}/${regime.desde.year} o teto é ${regime.tetoHoras} h. " +
							"O que passar disso é hora extra (+50%). Ajuste a carga sem reduzir o salário.",
						"/app/equipe",
					),
				)
			}
			// Cobertura de escala publicada para as próximas duas semanas.
			val segunda = hoje.with(DayOfWeek.MONDAY)
			for (semana in 0..1) {
				val inicio = segunda.plusWeeks(semana.toLong())
				val dias = (0..6L).map { inicio.plusDays(it) }.filter { !it.isBefore(hoje) }
				if (dias.isNotEmpty() && dias.any { d -> vivas.none { it.status == StatusEscala.PUBLICADA && it.periodo.contem(d) } }) {
					add(
						Aviso(
							if (semana == 0) NivelAviso.URGENTE else NivelAviso.ATENCAO,
							if (semana == 0) "Esta semana está sem escala publicada" else "A semana que vem está sem escala publicada",
							"A equipe precisa saber as folgas com antecedência. Gere e publique a semana de ${inicio.curta()}.",
							"/app/escalas",
						),
					)
				}
			}
			if (rascunhos.isNotEmpty()) {
				add(Aviso(NivelAviso.ATENCAO, "${rascunhos.size} rascunho(s) não publicado(s)", "A equipe só vê a escala depois de publicada.", "/app/escalas/${rascunhos.first().id}"))
			}
			if (paraDecidir > 0) add(Aviso(NivelAviso.ATENCAO, "$paraDecidir troca(s) esperando aprovação", "Os colegas já combinaram. Falta a gerência aprovar.", "/app/trocas"))
			ausencias.filter { it.ausencia.tipo == TipoAusencia.LICENCA_PATERNIDADE }.forEach {
				val ate = LicencaPaternidade.estabilidadeAte(it.ausencia)
				if (!ate.isBefore(hoje) && it.funcionarioId in nomes) {
					add(
						Aviso(
							NivelAviso.INFO,
							"Licença-paternidade: ${nomes[it.funcionarioId]}",
							"De ${it.ausencia.inicio.curta()} a ${it.ausencia.fim.curta()} (Lei 15.371/2026). Estabilidade no emprego até ${ate.curta()}.",
							"/app/equipe",
						),
					)
				}
			}
			val semLink = pessoas.count { !it.temLink }
			if (semLink > 0 && pessoas.isNotEmpty()) {
				add(Aviso(NivelAviso.INFO, "$semLink pessoa(s) sem link da escala", "Com o link, cada um vê os próprios turnos no celular e pede troca.", "/app/equipe"))
			}
		}

		return PainelSaida(
			hoje = hoje,
			regimeAtual = regimeSaida(regime),
			transicao = proximo?.let {
				val teto = it.tetoSemanalMin
				Transicao(regimeSaida(it), ChronoUnit.DAYS.between(hoje, it.desde), acima(teto))
			},
			contratosAcimaHoje = acimaHoje,
			equipeAtiva = pessoas.size,
			semLink = pessoas.count { !it.temLink },
			escalaAtual = atual?.let(EscalaResumo::de),
			proxima = proxima?.let(EscalaResumo::de),
			rascunhos = rascunhos.map(EscalaResumo::de),
			trocasParaDecidir = paraDecidir,
			ausentesHoje = ausencias.filter { it.ausencia.cobre(hoje) && it.funcionarioId in nomes }
				.map { "${nomes[it.funcionarioId]} (${it.ausencia.tipo.rotulo.lowercase()})" },
			avisos = avisos.sortedBy { it.nivel },
			configurado = Configuracao(
				funcoes = operacao.funcoes(empresa).isNotEmpty(),
				turnos = operacao.modelos(empresa).isNotEmpty(),
				cobertura = operacao.cobertura(empresa).isNotEmpty(),
				equipe = pessoas.isNotEmpty(),
				escala = vivas.any { it.status == StatusEscala.PUBLICADA },
			),
		)
	}
}

@RestController
@Tag(name = "Painel")
class PainelController(private val servico: PainelService) {
	@GetMapping("/api/painel")
	@Operation(summary = "Resumo do dia: regime de jornada, contagem para as 40 h, contratos acima do teto e pendências")
	fun painel(@AuthenticationPrincipal eu: UsuarioLogado) = servico.montar(eu)
}
