package io.github.taylorhdrescher.folga.trocas

import io.github.taylorhdrescher.folga.comum.Colunas
import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.comum.RegraNegocioException
import io.github.taylorhdrescher.folga.comum.regra
import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.github.taylorhdrescher.folga.equipe.EquipeRepositorio
import io.github.taylorhdrescher.folga.escala.ContextoService
import io.github.taylorhdrescher.folga.escala.EscalaLinha
import io.github.taylorhdrescher.folga.escala.EscalaRepositorio
import io.github.taylorhdrescher.folga.escala.EscalaService
import io.github.taylorhdrescher.folga.escala.TurnoSaida
import io.github.taylorhdrescher.folga.regras.Trocas as RegrasTrocas
import io.github.taylorhdrescher.folga.regras.Validador
import io.github.taylorhdrescher.folga.regras.curta
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import jakarta.validation.Valid
import java.sql.ResultSet
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

/*
 * Troca de turno entre colegas, em três passos:
 *   1. quem pede escolhe o colega e o(s) dia(s)  → PENDENTE_COLEGA
 *   2. o colega aceita                           → PENDENTE_GERENTE
 *   3. o gerente aprova                          → APROVADA (vira uma nova versão publicada)
 * Em qualquer passo dá para recusar (ou quem pediu cancelar). As regras da
 * CLT são conferidas nos três passos, porque a escala pode ter mudado.
 */

enum class StatusTroca(val rotulo: String) {
	PENDENTE_COLEGA("Esperando o colega"),
	PENDENTE_GERENTE("Esperando a gerência"),
	APROVADA("Aprovada"),
	RECUSADA("Recusada"),
	CANCELADA("Cancelada");

	val pendente: Boolean get() = this == PENDENTE_COLEGA || this == PENDENTE_GERENTE
}

data class Troca(
	val id: Long,
	val empresaId: Long,
	val escalaId: Long,
	val solicitanteId: Long,
	val colegaId: Long,
	val datas: List<LocalDate>,
	val mensagem: String?,
	val status: StatusTroca,
	val criadaEm: Instant,
	val decididaPor: String?,
	val motivoRecusa: String?,
	val escalaNovaId: Long?,
)

@Repository
class TrocaRepositorio(private val jdbc: JdbcClient) {

	private val mapear = { rs: ResultSet, _: Int ->
		Troca(
			id = rs.getLong("id"),
			empresaId = rs.getLong("empresa_id"),
			escalaId = rs.getLong("escala_id"),
			solicitanteId = rs.getLong("solicitante_id"),
			colegaId = rs.getLong("colega_id"),
			datas = rs.getString("datas").split(",").map(LocalDate::parse),
			mensagem = rs.getString("mensagem"),
			status = StatusTroca.valueOf(rs.getString("status")),
			criadaEm = Colunas.instante(rs, "criada_em"),
			decididaPor = rs.getString("decidida_por"),
			motivoRecusa = rs.getString("motivo_recusa"),
			escalaNovaId = rs.getLong("escala_nova_id").takeIf { !rs.wasNull() },
		)
	}

	fun buscar(empresa: Long, id: Long): Troca =
		jdbc.sql("select * from troca where id = :id and empresa_id = :e").param("id", id).param("e", empresa)
			.query(mapear).optional().orElseThrow { NaoEncontradoException("Troca não encontrada.") }

	fun listar(empresa: Long): List<Troca> =
		jdbc.sql("select * from troca where empresa_id = :e order by criada_em desc, id desc").param("e", empresa).query(mapear).list()

	fun doFuncionario(empresa: Long, funcionario: Long): List<Troca> =
		jdbc.sql("select * from troca where empresa_id = :e and (solicitante_id = :f or colega_id = :f) order by criada_em desc, id desc")
			.param("e", empresa).param("f", funcionario).query(mapear).list()

	fun criar(t: Troca): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql(
			"""insert into troca (empresa_id, escala_id, solicitante_id, colega_id, datas, mensagem, status, criada_em)
			   values (:e, :escala, :s, :c, :datas, :m, :st, :agora)""",
		)
			.param("e", t.empresaId).param("escala", t.escalaId).param("s", t.solicitanteId).param("c", t.colegaId)
			.param("datas", t.datas.sorted().joinToString(",")).param("m", t.mensagem).param("st", t.status.name)
			.param("agora", Colunas.gravar(t.criadaEm))
			.update(chave, "id")
		return chave.key!!.toLong()
	}

	fun responder(empresa: Long, id: Long, status: StatusTroca, agora: Instant) {
		jdbc.sql("update troca set status = :st, respondida_em = :agora where id = :id and empresa_id = :e")
			.param("st", status.name).param("agora", Colunas.gravar(agora)).param("id", id).param("e", empresa).update()
	}

	fun decidir(empresa: Long, id: Long, status: StatusTroca, agora: Instant, por: String?, motivo: String?, escalaNova: Long?) {
		jdbc.sql(
			"""update troca set status = :st, decidida_em = :agora, decidida_por = :por, motivo_recusa = :m, escala_nova_id = :nova
			   where id = :id and empresa_id = :e""",
		)
			.param("st", status.name).param("agora", Colunas.gravar(agora)).param("por", por).param("m", motivo)
			.param("nova", escalaNova).param("id", id).param("e", empresa).update()
	}
}

// ---------------------------------------------------------------------
// DTOs
// ---------------------------------------------------------------------

data class PropostaEntrada(
	@field:NotNull val colegaId: Long,
	@field:Size(min = 1, max = 2, message = "Escolha 1 ou 2 dias.") val datas: List<LocalDate>,
	@field:Size(max = 200) val mensagem: String? = null,
)

data class RecusaEntrada(@field:Size(max = 200) val motivo: String? = null)

data class PessoaCurta(val id: Long, val nome: String)

data class TrocaSaida(
	val id: Long,
	val solicitante: PessoaCurta,
	val colega: PessoaCurta,
	val datas: List<LocalDate>,
	val mensagem: String?,
	val status: StatusTroca,
	val statusRotulo: String,
	val criadaEm: Instant,
	val decididaPor: String?,
	val motivoRecusa: String?,
	val escalaNovaId: Long?,
	/** Os turnos das duas pessoas nesses dias, antes e depois da troca. */
	val antes: List<TurnoSaida>,
	val depois: List<TurnoSaida>,
)

data class AnaliseSaida(val possivel: Boolean, val problemas: List<String>, val antes: List<TurnoSaida>, val depois: List<TurnoSaida>)

// ---------------------------------------------------------------------
// Serviço
// ---------------------------------------------------------------------

@Service
class TrocaService(
	private val repo: TrocaRepositorio,
	private val escalas: EscalaRepositorio,
	private val escalaService: EscalaService,
	private val contextos: ContextoService,
	private val equipe: EquipeRepositorio,
	private val relogio: Clock,
) {
	private val validador = Validador()

	private data class Avaliada(val escala: EscalaLinha, val analise: RegrasTrocas.Analise, val antes: List<TurnoSaida>, val depois: List<TurnoSaida>)

	/** Confere a troca na escala publicada de agora (que pode ser mais nova que a do pedido). */
	private fun avaliar(empresa: Long, a: Long, b: Long, datas: List<LocalDate>): Avaliada {
		val hoje = LocalDate.now(relogio)
		if (datas.any { it.isBefore(hoje) }) throw RegraNegocioException("Não dá para trocar um dia que já passou.")
		val escala = escalas.publicadaEm(empresa, datas.first())
		if (escala == null || datas.any { !escala.periodo.contem(it) }) {
			throw RegraNegocioException("Esses dias não estão numa mesma escala publicada.")
		}
		val ctx = contextos.montar(empresa, escala.periodo)
		if (a !in ctx.funcionarios || b !in ctx.funcionarios) throw NaoEncontradoException("Funcionário não encontrado.")
		val alocacoes = escalas.alocacoes(escala.id)
		val analise = regra { RegrasTrocas.analisar(alocacoes, ctx, a, b, datas, validador) }
		val envolvidos = setOf(a, b)
		fun recorte(lista: List<io.github.taylorhdrescher.folga.regras.Alocacao>) =
			lista.filter { it.data in datas && it.funcionarioId in envolvidos }.sortedWith(compareBy({ it.data }, { it.funcionarioId })).map(TurnoSaida::de)
		return Avaliada(escala, analise, recorte(alocacoes), recorte(analise.alocacoes))
	}

	fun simular(empresa: Long, solicitante: Long, d: PropostaEntrada): AnaliseSaida {
		val av = avaliar(empresa, solicitante, d.colegaId, d.datas.distinct().sorted())
		return AnaliseSaida(av.analise.possivel, av.analise.problemas.map { it.mensagem }, av.antes, av.depois)
	}

	@Transactional
	fun propor(empresa: Long, solicitante: Long, d: PropostaEntrada): TrocaSaida {
		val datas = d.datas.distinct().sorted()
		val minhas = repo.doFuncionario(empresa, solicitante).filter { it.status.pendente }
		if (minhas.count { it.solicitanteId == solicitante } >= 3) throw RegraNegocioException("Você já tem 3 pedidos de troca em aberto. Espere a resposta.")
		if (minhas.any { t -> t.datas.any { it in datas } }) throw RegraNegocioException("Já existe um pedido de troca em aberto para esse dia.")
		val av = avaliar(empresa, solicitante, d.colegaId, datas)
		if (!av.analise.possivel) throw RegraNegocioException("Essa troca quebraria uma regra: ${av.analise.problemas.first().mensagem}")
		val id = repo.criar(
			Troca(
				0, empresa, av.escala.id, solicitante, d.colegaId, datas, d.mensagem?.trim()?.ifBlank { null },
				StatusTroca.PENDENTE_COLEGA, relogio.instant(), null, null, null,
			),
		)
		return saida(repo.buscar(empresa, id))
	}

	/** O colega responde. */
	@Transactional
	fun responder(empresa: Long, colega: Long, id: Long, aceitar: Boolean): TrocaSaida {
		val t = repo.buscar(empresa, id)
		if (t.colegaId != colega) throw NaoEncontradoException("Troca não encontrada.")
		if (t.status != StatusTroca.PENDENTE_COLEGA) throw RegraNegocioException("Essa troca já foi respondida.")
		if (aceitar) {
			val av = avaliar(empresa, t.solicitanteId, t.colegaId, t.datas)
			if (!av.analise.possivel) throw RegraNegocioException("A escala mudou e a troca não é mais possível: ${av.analise.problemas.first().mensagem}")
		}
		repo.responder(empresa, id, if (aceitar) StatusTroca.PENDENTE_GERENTE else StatusTroca.RECUSADA, relogio.instant())
		return saida(repo.buscar(empresa, id))
	}

	@Transactional
	fun cancelar(empresa: Long, solicitante: Long, id: Long): TrocaSaida {
		val t = repo.buscar(empresa, id)
		if (t.solicitanteId != solicitante) throw NaoEncontradoException("Troca não encontrada.")
		if (!t.status.pendente) throw RegraNegocioException("Essa troca já foi decidida.")
		repo.decidir(empresa, id, StatusTroca.CANCELADA, relogio.instant(), null, null, null)
		return saida(repo.buscar(empresa, id))
	}

	/** A gerência decide. Aprovar publica uma nova versão da escala com a troca. */
	@Transactional
	fun decidir(eu: UsuarioLogado, id: Long, aprovar: Boolean, motivo: String?): TrocaSaida {
		val t = repo.buscar(eu.empresaId, id)
		if (t.status != StatusTroca.PENDENTE_GERENTE) {
			throw RegraNegocioException(if (t.status == StatusTroca.PENDENTE_COLEGA) "O colega ainda não aceitou." else "Essa troca já foi decidida.")
		}
		if (!aprovar) {
			repo.decidir(eu.empresaId, id, StatusTroca.RECUSADA, relogio.instant(), eu.nome, motivo?.trim()?.ifBlank { null }, null)
			return saida(repo.buscar(eu.empresaId, id))
		}
		val av = avaliar(eu.empresaId, t.solicitanteId, t.colegaId, t.datas)
		if (!av.analise.possivel) throw RegraNegocioException("A escala mudou e a troca não é mais possível: ${av.analise.problemas.first().mensagem}")
		val nomes = nomes(eu.empresaId)
		val motivoVersao = "Troca entre ${nomes[t.solicitanteId]} e ${nomes[t.colegaId]} (${t.datas.joinToString(" e ") { it.curta() }})"
		val nova = escalaService.publicarVersaoCom(eu.empresaId, av.escala, av.analise.alocacoes, motivoVersao, eu.nome)
		repo.decidir(eu.empresaId, id, StatusTroca.APROVADA, relogio.instant(), eu.nome, null, nova)
		return saida(repo.buscar(eu.empresaId, id))
	}

	fun listar(empresa: Long, status: StatusTroca?): List<TrocaSaida> {
		val nomes = nomes(empresa)
		return repo.listar(empresa).filter { status == null || it.status == status }.map { saida(it, nomes) }
	}

	fun doFuncionario(empresa: Long, funcionario: Long): List<TrocaSaida> {
		val nomes = nomes(empresa)
		return repo.doFuncionario(empresa, funcionario).map { saida(it, nomes) }
	}

	fun pendentesGerencia(empresa: Long): Int = repo.listar(empresa).count { it.status == StatusTroca.PENDENTE_GERENTE }

	private fun nomes(empresa: Long) = equipe.listar(empresa).associate { it.id to it.nome }

	private fun saida(t: Troca, nomes: Map<Long, String> = nomes(t.empresaId)): TrocaSaida {
		// Aberta: compara com a escala que vale agora. Aprovada: a versão de
		// antes contra a versão que a troca publicou (as duas ficam guardadas).
		// Recusada ou cancelada: nada mudou, não há o que comparar.
		val nenhum = emptyList<TurnoSaida>() to emptyList<TurnoSaida>()
		val (antes, depois) = when {
			t.status.pendente ->
				runCatching { avaliar(t.empresaId, t.solicitanteId, t.colegaId, t.datas) }.map { it.antes to it.depois }.getOrDefault(nenhum)
			t.status == StatusTroca.APROVADA && t.escalaNovaId != null -> {
				val envolvidos = setOf(t.solicitanteId, t.colegaId)
				fun daVersao(id: Long) = escalas.alocacoes(id).filter { it.funcionarioId in envolvidos && it.data in t.datas }.map(TurnoSaida::de)
				daVersao(t.escalaId) to daVersao(t.escalaNovaId)
			}
			else -> nenhum
		}
		return TrocaSaida(
			t.id, PessoaCurta(t.solicitanteId, nomes[t.solicitanteId] ?: "—"), PessoaCurta(t.colegaId, nomes[t.colegaId] ?: "—"),
			t.datas, t.mensagem, t.status, t.status.rotulo, t.criadaEm, t.decididaPor, t.motivoRecusa, t.escalaNovaId, antes, depois,
		)
	}
}

// ---------------------------------------------------------------------
// Endereços (gerência). O lado do funcionário fica no portal.
// ---------------------------------------------------------------------

@RestController
@RequestMapping("/api/trocas")
@Tag(name = "Trocas")
class TrocaController(private val servico: TrocaService) {

	@GetMapping
	fun listar(@AuthenticationPrincipal eu: UsuarioLogado, @RequestParam(required = false) status: StatusTroca?) = servico.listar(eu.empresaId, status)

	@PostMapping("/{id}/aprovar")
	@Operation(summary = "Aprova a troca: confere as regras de novo e publica uma nova versão da escala")
	fun aprovar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.decidir(eu, id, true, null)

	@PostMapping("/{id}/recusar")
	fun recusar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long, @Valid @RequestBody(required = false) d: RecusaEntrada?) =
		servico.decidir(eu, id, false, d?.motivo)
}
