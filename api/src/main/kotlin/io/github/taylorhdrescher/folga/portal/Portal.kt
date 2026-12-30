package io.github.taylorhdrescher.folga.portal

import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.comum.Tokens
import io.github.taylorhdrescher.folga.empresa.EmpresaRepositorio
import io.github.taylorhdrescher.folga.equipe.EquipeRepositorio
import io.github.taylorhdrescher.folga.escala.EscalaRepositorio
import io.github.taylorhdrescher.folga.escala.StatusEscala
import io.github.taylorhdrescher.folga.escala.TurnoSaida
import io.github.taylorhdrescher.folga.operacao.OperacaoRepositorio
import io.github.taylorhdrescher.folga.operacao.OperacaoService
import io.github.taylorhdrescher.folga.regras.Alocacao
import io.github.taylorhdrescher.folga.regras.CalculoHoras
import io.github.taylorhdrescher.folga.trocas.AnaliseSaida
import io.github.taylorhdrescher.folga.trocas.PropostaEntrada
import io.github.taylorhdrescher.folga.trocas.TrocaSaida
import io.github.taylorhdrescher.folga.trocas.TrocaService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.CacheControl
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.stereotype.Service
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/*
 * O portal do funcionário: um link pessoal (/f/<token>) que abre no
 * celular, sem senha. O token é segredo de 256 bits; no banco fica só o
 * hash, então nem quem tem acesso ao banco consegue montar o link.
 * Mostra só o necessário (LGPD): a própria escala e, dos colegas, nome e
 * horário nos dias em que dá para trocar. Nada de salário.
 */

data class DiaPortal(
	val data: LocalDate,
	val feriado: String?,
	val turno: TurnoSaida?,
	val funcao: String?,
	/** Quem mais trabalha nesse dia na mesma função (para combinar a troca). */
	val colegas: List<ColegaNoDia>,
)

data class ColegaNoDia(val id: Long, val nome: String, val inicio: String, val fim: String)

data class ColegaPortal(val id: Long, val nome: String, val funcoes: List<String>)

data class PortalSaida(
	val id: Long,
	val nome: String,
	val empresa: String,
	val funcoes: List<String>,
	val hoje: LocalDate,
	val versaoPublicada: Instant?,
	val dias: List<DiaPortal>,
	val proximaFolga: LocalDate?,
	val domingosLivres: Int,
	val minutosNaSemana: Int,
	val cargaSemanalMin: Int,
	val colegas: List<ColegaPortal>,
	val trocas: List<TrocaSaida>,
)

@Service
class PortalService(
	private val equipe: EquipeRepositorio,
	private val empresas: EmpresaRepositorio,
	private val escalas: EscalaRepositorio,
	private val operacao: OperacaoRepositorio,
	private val operacaoService: OperacaoService,
	private val trocas: TrocaService,
	private val relogio: Clock,
) {
	/** (empresa, funcionário) do link, ou 404. Formato inválido nem vai ao banco. */
	fun dono(token: String): Pair<Long, Long> {
		if (!Tokens.formatoValido(token)) throw NaoEncontradoException("Link inválido ou desativado.")
		return equipe.porToken(Tokens.hash(token)) ?: throw NaoEncontradoException("Link inválido ou desativado.")
	}

	/** Turnos publicados de uma semana atrás até o fim da última escala publicada. */
	private fun publicados(empresa: Long, hoje: LocalDate): Pair<List<Alocacao>, Instant?> {
		val desde = hoje.minusDays(7)
		val vivas = escalas.vivas(empresa).filter { it.status == StatusEscala.PUBLICADA && !it.fim.isBefore(desde) }
		val alocacoes = vivas.flatMap { escalas.alocacoes(it.id) }.filter { !it.data.isBefore(desde) }
		return alocacoes to vivas.mapNotNull { it.publicadaEm }.maxOrNull()
	}

	fun ver(token: String): PortalSaida {
		val (empresaId, eu) = dono(token)
		val hoje = LocalDate.now(relogio)
		val empresa = empresas.buscar(empresaId)
		val pessoas = equipe.listar(empresaId, incluirInativos = false).associateBy { it.id }
		val me = pessoas.getValue(eu)
		val funcoes = operacao.funcoes(empresaId).associate { it.id to it.nome }
		val (alocacoes, publicadaEm) = publicados(empresaId, hoje)
		val minhas = alocacoes.filter { it.funcionarioId == eu }.associateBy { it.data }
		val porDia = alocacoes.groupBy { it.data }
		val dias = if (alocacoes.isEmpty()) emptyList() else {
			val inicio = alocacoes.minOf { it.data }
			val fim = alocacoes.maxOf { it.data }
			val feriados = operacaoService.feriadosEntre(empresaId, inicio, fim)
			generateSequence(inicio) { it.plusDays(1) }.takeWhile { !it.isAfter(fim) }.map { data ->
				val meu = minhas[data]
				DiaPortal(
					data = data,
					feriado = feriados[data],
					turno = meu?.let(TurnoSaida::de),
					funcao = meu?.let { funcoes[it.funcaoId] },
					colegas = porDia[data].orEmpty()
						.filter { it.funcionarioId != eu && it.funcionarioId in pessoas && pessoas.getValue(it.funcionarioId).funcoes.any { f -> f in me.funcoes } }
						.map { ColegaNoDia(it.funcionarioId, primeiroNome(pessoas.getValue(it.funcionarioId).nome), TurnoSaida.de(it).inicio, TurnoSaida.de(it).fim) },
				)
			}.toList()
		}
		val semana = hoje.with(DayOfWeek.MONDAY)
		val futuros = dias.filter { !it.data.isBefore(hoje) }
		return PortalSaida(
			id = me.id,
			nome = me.nome,
			empresa = empresa.nome,
			funcoes = me.funcoes.mapNotNull { funcoes[it] },
			hoje = hoje,
			versaoPublicada = publicadaEm,
			dias = dias,
			proximaFolga = futuros.firstOrNull { it.turno == null }?.data,
			domingosLivres = futuros.count { it.data.dayOfWeek == DayOfWeek.SUNDAY && it.turno == null },
			minutosNaSemana = minhas.values.filter { !it.data.isBefore(semana) && it.data.isBefore(semana.plusDays(7)) }.sumOf { CalculoHoras.computadoMin(it.turno) },
			cargaSemanalMin = me.cargaSemanalMin,
			// Para trocar, o colega precisa fazer pelo menos uma função em comum.
			colegas = pessoas.values.filter { it.id != eu && it.funcoes.any { f -> f in me.funcoes } }
				.map { ColegaPortal(it.id, primeiroNome(it.nome), it.funcoes.mapNotNull { f -> funcoes[f] }) },
			trocas = trocas.doFuncionario(empresaId, eu),
		)
	}

	/** Agenda no formato iCalendar (RFC 5545): assinar no Google Agenda ou no celular. */
	fun agenda(token: String): String {
		val (empresaId, eu) = dono(token)
		val hoje = LocalDate.now(relogio)
		val empresa = empresas.buscar(empresaId)
		val funcoes = operacao.funcoes(empresaId).associate { it.id to it.nome }
		val (alocacoes, _) = publicados(empresaId, hoje)
		val carimbo = relogio.instant().atOffset(ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
		val local = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
		val linhas = mutableListOf(
			"BEGIN:VCALENDAR", "VERSION:2.0", "PRODID:-//Folga//Escala 5x2//PT-BR", "CALSCALE:GREGORIAN", "METHOD:PUBLISH",
			"X-WR-CALNAME:${texto("Escala · ${empresa.nome}")}", "X-WR-TIMEZONE:America/Sao_Paulo",
			// O Brasil não tem horário de verão desde 2019: um fuso fixo de -03:00.
			"BEGIN:VTIMEZONE", "TZID:America/Sao_Paulo", "BEGIN:STANDARD", "DTSTART:19700101T000000",
			"TZOFFSETFROM:-0300", "TZOFFSETTO:-0300", "TZNAME:-03", "END:STANDARD", "END:VTIMEZONE",
		)
		for (a in alocacoes.filter { it.funcionarioId == eu }) {
			val funcao = funcoes[a.funcaoId] ?: "Turno"
			val intervalo = a.turno.intervaloInicio?.let { " · intervalo ${it} (${a.turno.intervaloMin} min)" } ?: ""
			linhas += listOf(
				"BEGIN:VEVENT",
				"UID:folga-$empresaId-$eu-${a.data}@folga",
				"DTSTAMP:$carimbo",
				"DTSTART;TZID=America/Sao_Paulo:${a.inicio.format(local)}",
				"DTEND;TZID=America/Sao_Paulo:${a.fim.format(local)}",
				"SUMMARY:${texto("$funcao · ${empresa.nome}")}",
				"DESCRIPTION:${texto("Turno publicado na escala$intervalo")}",
				"END:VEVENT",
			)
		}
		linhas += "END:VCALENDAR"
		return linhas.joinToString("\r\n", postfix = "\r\n")
	}

	fun simularTroca(token: String, d: PropostaEntrada): AnaliseSaida {
		val (empresa, eu) = dono(token)
		return trocas.simular(empresa, eu, d)
	}

	fun proporTroca(token: String, d: PropostaEntrada): TrocaSaida {
		val (empresa, eu) = dono(token)
		return trocas.propor(empresa, eu, d)
	}

	fun responderTroca(token: String, id: Long, aceitar: Boolean): TrocaSaida {
		val (empresa, eu) = dono(token)
		return trocas.responder(empresa, eu, id, aceitar)
	}

	fun cancelarTroca(token: String, id: Long): TrocaSaida {
		val (empresa, eu) = dono(token)
		return trocas.cancelar(empresa, eu, id)
	}

	private fun primeiroNome(nome: String): String {
		val partes = nome.trim().split(Regex("\\s+"))
		return if (partes.size == 1) partes[0] else "${partes[0]} ${partes.last().first()}."
	}

	/** Escapa texto do iCalendar (vírgula, ponto e vírgula, barra, quebra de linha). */
	private fun texto(s: String) = s.replace("\\", "\\\\").replace(";", "\\;").replace(",", "\\,").replace("\n", "\\n")
}

@RestController
@RequestMapping("/api/publico/f/{token}")
@Tag(name = "Portal do funcionário")
class PortalController(private val servico: PortalService) {

	@GetMapping
	@Operation(summary = "A escala da própria pessoa (link pessoal, sem senha)")
	fun ver(@PathVariable token: String): ResponseEntity<PortalSaida> =
		ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(servico.ver(token))

	@GetMapping("/agenda.ics", produces = ["text/calendar"])
	@Operation(summary = "Os turnos em formato de agenda (.ics)")
	fun agenda(@PathVariable token: String): ResponseEntity<String> =
		ResponseEntity.ok()
			.contentType(MediaType("text", "calendar", Charsets.UTF_8))
			.header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"escala.ics\"")
			.cacheControl(CacheControl.noStore())
			.body(servico.agenda(token))

	@PostMapping("/trocas/simular")
	@Operation(summary = "Confere se uma troca é possível antes de pedir")
	fun simular(@PathVariable token: String, @Valid @RequestBody d: PropostaEntrada) = servico.simularTroca(token, d)

	@PostMapping("/trocas")
	fun propor(@PathVariable token: String, @Valid @RequestBody d: PropostaEntrada) = servico.proporTroca(token, d)

	@PostMapping("/trocas/{id}/aceitar")
	fun aceitar(@PathVariable token: String, @PathVariable id: Long) = servico.responderTroca(token, id, true)

	@PostMapping("/trocas/{id}/recusar")
	fun recusar(@PathVariable token: String, @PathVariable id: Long) = servico.responderTroca(token, id, false)

	@PostMapping("/trocas/{id}/cancelar")
	fun cancelar(@PathVariable token: String, @PathVariable id: Long) = servico.cancelarTroca(token, id)
}
