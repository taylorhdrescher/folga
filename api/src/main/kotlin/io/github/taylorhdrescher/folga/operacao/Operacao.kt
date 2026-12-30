package io.github.taylorhdrescher.folga.operacao

import io.github.taylorhdrescher.folga.comum.Colunas
import io.github.taylorhdrescher.folga.comum.Horas
import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.comum.RegraNegocioException
import io.github.taylorhdrescher.folga.comum.regra
import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.github.taylorhdrescher.folga.regras.CalculoHoras
import io.github.taylorhdrescher.folga.regras.Demanda
import io.github.taylorhdrescher.folga.regras.DiaCobertura
import io.github.taylorhdrescher.folga.regras.FeriadosNacionais
import io.github.taylorhdrescher.folga.regras.Turno
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.sql.ResultSet
import java.time.LocalDate

/*
 * A operação da empresa: funções (caixa, cozinha...), modelos de turno,
 * cobertura mínima por horário e feriados locais.
 */

data class Funcao(val id: Long, val nome: String, val cor: String)

data class ModeloTurno(val id: Long, val nome: String, val turno: Turno)

data class CoberturaLinha(val id: Long, val demanda: Demanda)

data class FeriadoLocal(val id: Long, val data: LocalDate, val nome: String)

// ---------------------------------------------------------------------
// Repositório (SQL à mão: o filtro por empresa_id está em toda consulta)
// ---------------------------------------------------------------------

@Repository
class OperacaoRepositorio(private val jdbc: JdbcClient) {

	private fun turnoDe(rs: ResultSet) = Turno(
		Colunas.hora(rs, "inicio"),
		Colunas.hora(rs, "fim"),
		Colunas.horaOuNulo(rs, "intervalo_inicio"),
		rs.getInt("intervalo_min"),
	)

	fun funcoes(empresa: Long): List<Funcao> =
		jdbc.sql("select id, nome, cor from funcao where empresa_id = :e order by id").param("e", empresa)
			.query { rs, _ -> Funcao(rs.getLong("id"), rs.getString("nome"), rs.getString("cor")) }.list()

	fun funcao(empresa: Long, id: Long): Funcao = funcoes(empresa).firstOrNull { it.id == id } ?: throw NaoEncontradoException("Função não encontrada.")

	fun criarFuncao(empresa: Long, nome: String, cor: String): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql("insert into funcao (empresa_id, nome, cor) values (:e, :nome, :cor)")
			.param("e", empresa).param("nome", nome).param("cor", cor).update(chave, "id")
		return chave.key!!.toLong()
	}

	fun atualizarFuncao(empresa: Long, id: Long, nome: String, cor: String): Int =
		jdbc.sql("update funcao set nome = :nome, cor = :cor where id = :id and empresa_id = :e")
			.param("nome", nome).param("cor", cor).param("id", id).param("e", empresa).update()

	fun funcaoEmUso(empresa: Long, id: Long): Boolean =
		jdbc.sql("select count(*) from alocacao a join escala s on s.id = a.escala_id where s.empresa_id = :e and a.funcao_id = :id")
			.param("e", empresa).param("id", id).query(Long::class.java).single() > 0

	fun apagarFuncao(empresa: Long, id: Long): Int =
		jdbc.sql("delete from funcao where id = :id and empresa_id = :e").param("id", id).param("e", empresa).update()

	fun modelos(empresa: Long): List<ModeloTurno> =
		jdbc.sql("select * from modelo_turno where empresa_id = :e order by inicio, fim, id").param("e", empresa)
			.query { rs, _ -> ModeloTurno(rs.getLong("id"), rs.getString("nome"), turnoDe(rs)) }.list()

	fun salvarModelo(empresa: Long, id: Long?, nome: String, t: Turno): Long {
		if (id == null) {
			val chave = GeneratedKeyHolder()
			jdbc.sql(
				"""insert into modelo_turno (empresa_id, nome, inicio, fim, intervalo_inicio, intervalo_min)
				   values (:e, :nome, :inicio, :fim, :ii, :im)""",
			).param("e", empresa).param("nome", nome).param("inicio", t.inicio).param("fim", t.fim)
				.param("ii", t.intervaloInicio).param("im", t.intervaloMin).update(chave, "id")
			return chave.key!!.toLong()
		}
		val n = jdbc.sql(
			"""update modelo_turno set nome = :nome, inicio = :inicio, fim = :fim, intervalo_inicio = :ii, intervalo_min = :im
			   where id = :id and empresa_id = :e""",
		).param("nome", nome).param("inicio", t.inicio).param("fim", t.fim).param("ii", t.intervaloInicio)
			.param("im", t.intervaloMin).param("id", id).param("e", empresa).update()
		if (n == 0) throw NaoEncontradoException("Modelo de turno não encontrado.")
		return id
	}

	fun apagarModelo(empresa: Long, id: Long): Int =
		jdbc.sql("delete from modelo_turno where id = :id and empresa_id = :e").param("id", id).param("e", empresa).update()

	fun cobertura(empresa: Long): List<CoberturaLinha> =
		jdbc.sql("select * from cobertura where empresa_id = :e order by funcao_id, dia, inicio").param("e", empresa)
			.query { rs, _ ->
				CoberturaLinha(
					rs.getLong("id"),
					Demanda(rs.getLong("funcao_id"), DiaCobertura.valueOf(rs.getString("dia")), Colunas.hora(rs, "inicio"), Colunas.hora(rs, "fim"), rs.getInt("quantidade")),
				)
			}.list()

	fun substituirCobertura(empresa: Long, demandas: List<Demanda>) {
		jdbc.sql("delete from cobertura where empresa_id = :e").param("e", empresa).update()
		for (d in demandas) {
			jdbc.sql("insert into cobertura (empresa_id, funcao_id, dia, inicio, fim, quantidade) values (:e, :f, :dia, :i, :fim, :q)")
				.param("e", empresa).param("f", d.funcaoId).param("dia", d.dia.name).param("i", d.inicio).param("fim", d.fim)
				.param("q", d.quantidade).update()
		}
	}

	fun feriadosLocais(empresa: Long): List<FeriadoLocal> =
		jdbc.sql("select * from feriado_local where empresa_id = :e order by data").param("e", empresa)
			.query { rs, _ -> FeriadoLocal(rs.getLong("id"), Colunas.data(rs, "data"), rs.getString("nome")) }.list()

	fun criarFeriado(empresa: Long, data: LocalDate, nome: String): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql("insert into feriado_local (empresa_id, data, nome) values (:e, :d, :n)")
			.param("e", empresa).param("d", data).param("n", nome).update(chave, "id")
		return chave.key!!.toLong()
	}

	fun apagarFeriado(empresa: Long, id: Long): Int =
		jdbc.sql("delete from feriado_local where id = :id and empresa_id = :e").param("id", id).param("e", empresa).update()
}

// ---------------------------------------------------------------------
// DTOs
// ---------------------------------------------------------------------

private const val HORA = "^([01]\\d|2[0-3]):[0-5]\\d$"

data class FuncaoEntrada(
	@field:NotBlank(message = "Dê um nome à função.") @field:Size(max = 60) val nome: String,
	@field:Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "Cor no formato #RRGGBB.") val cor: String = "#7c5cff",
)

data class ModeloEntrada(
	@field:NotBlank(message = "Dê um nome ao turno.") @field:Size(max = 60) val nome: String,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val inicio: String,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val fim: String,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val intervaloInicio: String? = null,
	@field:Min(0) @field:Max(300) val intervaloMin: Int = 0,
) {
	fun turno(): Turno = regra {
		Turno(Horas.ler(inicio, "Início"), Horas.ler(fim, "Fim"), intervaloInicio?.takeIf { it.isNotBlank() }?.let { Horas.ler(it, "Intervalo") }, intervaloMin)
	}
}

data class ModeloSaida(
	val id: Long, val nome: String, val inicio: String, val fim: String, val intervaloInicio: String?, val intervaloMin: Int,
	val trabalhadoMin: Int, val computadoMin: Int, val noturnoMin: Int,
) {
	companion object {
		fun de(m: ModeloTurno) = ModeloSaida(
			m.id, m.nome, Horas.texto(m.turno.inicio), Horas.texto(m.turno.fim), m.turno.intervaloInicio?.let(Horas::texto),
			m.turno.intervaloMin, m.turno.trabalhadoMin, CalculoHoras.computadoMin(m.turno), CalculoHoras.noturnoRealMin(m.turno),
		)
	}
}

data class CoberturaItem(
	@field:NotNull val funcaoId: Long,
	@field:NotNull val dia: DiaCobertura,
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val inicio: String,
	/** 00:00 = meia-noite (fim do dia). */
	@field:Pattern(regexp = HORA, message = "Use HH:mm.") val fim: String,
	@field:Min(1) @field:Max(99) val quantidade: Int,
)

data class CoberturaEntrada(@field:Size(max = 400, message = "Cobertura grande demais.") val itens: List<@Valid CoberturaItem>)

data class FeriadoEntrada(val data: LocalDate, @field:NotBlank(message = "Dê um nome ao feriado.") @field:Size(max = 80) val nome: String)

data class FeriadoSaida(val id: Long?, val data: LocalDate, val nome: String, val nacional: Boolean)

// ---------------------------------------------------------------------
// Serviço
// ---------------------------------------------------------------------

@Service
class OperacaoService(private val repo: OperacaoRepositorio) {

	fun funcoes(empresa: Long) = repo.funcoes(empresa)

	@Transactional
	fun criarFuncao(empresa: Long, d: FuncaoEntrada): Funcao {
		if (repo.funcoes(empresa).any { it.nome.equals(d.nome.trim(), ignoreCase = true) }) throw RegraNegocioException("Já existe uma função com esse nome.")
		if (repo.funcoes(empresa).size >= 12) throw RegraNegocioException("Use no máximo 12 funções.")
		return repo.funcao(empresa, repo.criarFuncao(empresa, d.nome.trim(), d.cor.lowercase()))
	}

	@Transactional
	fun atualizarFuncao(empresa: Long, id: Long, d: FuncaoEntrada): Funcao {
		if (repo.atualizarFuncao(empresa, id, d.nome.trim(), d.cor.lowercase()) == 0) throw NaoEncontradoException("Função não encontrada.")
		return repo.funcao(empresa, id)
	}

	@Transactional
	fun apagarFuncao(empresa: Long, id: Long) {
		repo.funcao(empresa, id)
		// Apagar levaria junto turnos de escalas já publicadas (o histórico).
		if (repo.funcaoEmUso(empresa, id)) throw RegraNegocioException("Essa função aparece em escalas salvas. Renomeie em vez de apagar.")
		repo.apagarFuncao(empresa, id)
	}

	fun modelos(empresa: Long) = repo.modelos(empresa)

	@Transactional
	fun salvarModelo(empresa: Long, id: Long?, d: ModeloEntrada): ModeloTurno {
		val turno = d.turno()
		if (id == null && repo.modelos(empresa).size >= 30) throw RegraNegocioException("Use no máximo 30 modelos de turno.")
		val salvo = repo.salvarModelo(empresa, id, d.nome.trim(), turno)
		return repo.modelos(empresa).first { it.id == salvo }
	}

	@Transactional
	fun apagarModelo(empresa: Long, id: Long) {
		if (repo.apagarModelo(empresa, id) == 0) throw NaoEncontradoException("Modelo de turno não encontrado.")
	}

	fun cobertura(empresa: Long) = repo.cobertura(empresa)

	@Transactional
	fun substituirCobertura(empresa: Long, d: CoberturaEntrada): List<CoberturaLinha> {
		val minhas = repo.funcoes(empresa).map { it.id }.toSet()
		val demandas = d.itens.map { item ->
			// Função de outra empresa é tratada como inexistente.
			if (item.funcaoId !in minhas) throw NaoEncontradoException("Função não encontrada.")
			regra { Demanda(item.funcaoId, item.dia, Horas.ler(item.inicio, "Início"), Horas.ler(item.fim, "Fim"), item.quantidade) }
		}
		repo.substituirCobertura(empresa, demandas)
		return repo.cobertura(empresa)
	}

	/** Nacionais do ano + os locais cadastrados pela empresa. */
	fun feriados(empresa: Long, ano: Int): List<FeriadoSaida> {
		val nacionais = FeriadosNacionais.doAno(ano).map { (data, nome) -> FeriadoSaida(null, data, nome, true) }
		val locais = repo.feriadosLocais(empresa).filter { it.data.year == ano }.map { FeriadoSaida(it.id, it.data, it.nome, false) }
		return (nacionais + locais).sortedBy { it.data }
	}

	/** Mapa data → nome, para as regras. */
	fun feriadosEntre(empresa: Long, inicio: LocalDate, fim: LocalDate): Map<LocalDate, String> =
		FeriadosNacionais.entre(inicio, fim) +
			repo.feriadosLocais(empresa).filter { !it.data.isBefore(inicio) && !it.data.isAfter(fim) }.associate { it.data to it.nome }

	@Transactional
	fun criarFeriado(empresa: Long, d: FeriadoEntrada): FeriadoSaida {
		if (d.data in FeriadosNacionais.doAno(d.data.year)) throw RegraNegocioException("Essa data já é feriado nacional.")
		if (repo.feriadosLocais(empresa).any { it.data == d.data }) throw RegraNegocioException("Já existe um feriado nessa data.")
		val id = repo.criarFeriado(empresa, d.data, d.nome.trim())
		return FeriadoSaida(id, d.data, d.nome.trim(), false)
	}

	@Transactional
	fun apagarFeriado(empresa: Long, id: Long) {
		if (repo.apagarFeriado(empresa, id) == 0) throw NaoEncontradoException("Feriado não encontrado.")
	}
}

// ---------------------------------------------------------------------
// Endereços
// ---------------------------------------------------------------------

@RestController
@RequestMapping("/api")
@Tag(name = "Operação")
class OperacaoController(private val servico: OperacaoService) {

	@GetMapping("/funcoes")
	fun funcoes(@AuthenticationPrincipal e: UsuarioLogado) = servico.funcoes(e.empresaId)

	@PostMapping("/funcoes")
	@ResponseStatus(HttpStatus.CREATED)
	fun criarFuncao(@AuthenticationPrincipal e: UsuarioLogado, @Valid @RequestBody d: FuncaoEntrada) = servico.criarFuncao(e.empresaId, d)

	@PutMapping("/funcoes/{id}")
	fun atualizarFuncao(@AuthenticationPrincipal e: UsuarioLogado, @PathVariable id: Long, @Valid @RequestBody d: FuncaoEntrada) =
		servico.atualizarFuncao(e.empresaId, id, d)

	@DeleteMapping("/funcoes/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun apagarFuncao(@AuthenticationPrincipal e: UsuarioLogado, @PathVariable id: Long) = servico.apagarFuncao(e.empresaId, id)

	@GetMapping("/turnos")
	fun modelos(@AuthenticationPrincipal e: UsuarioLogado) = servico.modelos(e.empresaId).map(ModeloSaida::de)

	@PostMapping("/turnos")
	@ResponseStatus(HttpStatus.CREATED)
	fun criarModelo(@AuthenticationPrincipal e: UsuarioLogado, @Valid @RequestBody d: ModeloEntrada) = ModeloSaida.de(servico.salvarModelo(e.empresaId, null, d))

	@PutMapping("/turnos/{id}")
	fun atualizarModelo(@AuthenticationPrincipal e: UsuarioLogado, @PathVariable id: Long, @Valid @RequestBody d: ModeloEntrada) =
		ModeloSaida.de(servico.salvarModelo(e.empresaId, id, d))

	@DeleteMapping("/turnos/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun apagarModelo(@AuthenticationPrincipal e: UsuarioLogado, @PathVariable id: Long) = servico.apagarModelo(e.empresaId, id)

	@GetMapping("/cobertura")
	fun cobertura(@AuthenticationPrincipal e: UsuarioLogado) = servico.cobertura(e.empresaId).map(::coberturaSaida)

	@PutMapping("/cobertura")
	@Operation(summary = "Troca a cobertura mínima inteira (o site manda a grade toda de uma vez)")
	fun substituirCobertura(@AuthenticationPrincipal e: UsuarioLogado, @Valid @RequestBody d: CoberturaEntrada) =
		servico.substituirCobertura(e.empresaId, d).map(::coberturaSaida)

	@GetMapping("/feriados")
	fun feriados(@AuthenticationPrincipal e: UsuarioLogado, @RequestParam ano: Int) = servico.feriados(e.empresaId, ano.coerceIn(2000, 2100))

	@PostMapping("/feriados")
	@ResponseStatus(HttpStatus.CREATED)
	fun criarFeriado(@AuthenticationPrincipal e: UsuarioLogado, @Valid @RequestBody d: FeriadoEntrada) = servico.criarFeriado(e.empresaId, d)

	@DeleteMapping("/feriados/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun apagarFeriado(@AuthenticationPrincipal e: UsuarioLogado, @PathVariable id: Long) = servico.apagarFeriado(e.empresaId, id)

	private fun coberturaSaida(c: CoberturaLinha) = mapOf(
		"id" to c.id,
		"funcaoId" to c.demanda.funcaoId,
		"dia" to c.demanda.dia,
		"inicio" to Horas.texto(c.demanda.inicio),
		"fim" to Horas.texto(c.demanda.fim),
		"quantidade" to c.demanda.quantidade,
	)
}

