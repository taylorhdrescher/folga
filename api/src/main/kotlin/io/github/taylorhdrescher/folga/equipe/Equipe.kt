package io.github.taylorhdrescher.folga.equipe

import io.github.taylorhdrescher.folga.comum.Colunas
import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.comum.RegraNegocioException
import io.github.taylorhdrescher.folga.comum.Tokens
import io.github.taylorhdrescher.folga.comum.regra
import io.github.taylorhdrescher.folga.empresa.EmpresaRepositorio
import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.github.taylorhdrescher.folga.operacao.OperacaoRepositorio
import io.github.taylorhdrescher.folga.regras.Ausencia
import io.github.taylorhdrescher.folga.regras.Custos
import io.github.taylorhdrescher.folga.regras.Funcionario
import io.github.taylorhdrescher.folga.regras.LicencaPaternidade
import io.github.taylorhdrescher.folga.regras.TabelaJornada
import io.github.taylorhdrescher.folga.regras.TipoAusencia
import io.github.taylorhdrescher.folga.regras.formatarDuracao
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.security.access.AccessDeniedException
import org.springframework.security.core.annotation.AuthenticationPrincipal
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
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Um funcionário como está salvo (com o que as regras não precisam: ativo, link...). */
data class FuncionarioCadastro(
	val id: Long,
	val nome: String,
	val cargaSemanalMin: Int,
	val salarioCentavos: Long,
	val menorDeIdade: Boolean,
	val aprendiz: Boolean,
	val folgasPreferidas: Set<DayOfWeek>,
	val ativo: Boolean,
	val funcoes: Set<Long>,
	val temLink: Boolean,
) {
	fun paraRegras(ausencias: List<Ausencia>) =
		Funcionario(id, nome, funcoes, cargaSemanalMin, salarioCentavos, menorDeIdade, aprendiz, folgasPreferidas, ausencias)
}

data class AusenciaLinha(val id: Long, val funcionarioId: Long, val ausencia: Ausencia, val observacao: String?)

@Repository
class EquipeRepositorio(private val jdbc: JdbcClient) {

	fun listar(empresa: Long, incluirInativos: Boolean = true): List<FuncionarioCadastro> {
		val funcoes = jdbc.sql(
			"""select ff.funcionario_id, ff.funcao_id from funcionario_funcao ff
			   join funcionario f on f.id = ff.funcionario_id where f.empresa_id = :e""",
		).param("e", empresa).query { rs, _ -> rs.getLong(1) to rs.getLong(2) }.list()
			.groupBy({ it.first }, { it.second })
		return jdbc.sql(
			"select * from funcionario where empresa_id = :e ${if (incluirInativos) "" else "and ativo = true"} order by nome, id",
		).param("e", empresa).query { rs, _ ->
			val id = rs.getLong("id")
			FuncionarioCadastro(
				id = id,
				nome = rs.getString("nome"),
				cargaSemanalMin = rs.getInt("carga_semanal_min"),
				salarioCentavos = rs.getLong("salario_centavos"),
				menorDeIdade = rs.getBoolean("menor_de_idade"),
				aprendiz = rs.getBoolean("aprendiz"),
				folgasPreferidas = lerDias(rs.getString("folgas_preferidas")),
				ativo = rs.getBoolean("ativo"),
				funcoes = funcoes[id].orEmpty().toSet(),
				temLink = rs.getString("token_hash") != null,
			)
		}.list()
	}

	fun buscar(empresa: Long, id: Long): FuncionarioCadastro =
		listar(empresa).firstOrNull { it.id == id } ?: throw NaoEncontradoException("Funcionário não encontrado.")

	fun salvar(empresa: Long, id: Long?, f: FuncionarioCadastro, agora: Instant): Long {
		val salvo = if (id == null) {
			val chave = GeneratedKeyHolder()
			jdbc.sql(
				"""insert into funcionario (empresa_id, nome, carga_semanal_min, salario_centavos, menor_de_idade, aprendiz, folgas_preferidas, ativo, criado_em)
				   values (:e, :nome, :carga, :salario, :menor, :aprendiz, :folgas, true, :agora)""",
			).param("e", empresa).param("nome", f.nome).param("carga", f.cargaSemanalMin).param("salario", f.salarioCentavos)
				.param("menor", f.menorDeIdade).param("aprendiz", f.aprendiz).param("folgas", gravarDias(f.folgasPreferidas))
				.param("agora", Colunas.gravar(agora)).update(chave, "id")
			chave.key!!.toLong()
		} else {
			val n = jdbc.sql(
				"""update funcionario set nome = :nome, carga_semanal_min = :carga, salario_centavos = :salario,
				   menor_de_idade = :menor, aprendiz = :aprendiz, folgas_preferidas = :folgas
				   where id = :id and empresa_id = :e""",
			).param("nome", f.nome).param("carga", f.cargaSemanalMin).param("salario", f.salarioCentavos)
				.param("menor", f.menorDeIdade).param("aprendiz", f.aprendiz).param("folgas", gravarDias(f.folgasPreferidas))
				.param("id", id).param("e", empresa).update()
			if (n == 0) throw NaoEncontradoException("Funcionário não encontrado.")
			id
		}
		jdbc.sql("delete from funcionario_funcao where funcionario_id = :id").param("id", salvo).update()
		for (funcao in f.funcoes) {
			jdbc.sql("insert into funcionario_funcao (funcionario_id, funcao_id) values (:f, :fn)").param("f", salvo).param("fn", funcao).update()
		}
		return salvo
	}

	fun definirAtivo(empresa: Long, id: Long, ativo: Boolean): Int =
		jdbc.sql("update funcionario set ativo = :a where id = :id and empresa_id = :e").param("a", ativo).param("id", id).param("e", empresa).update()

	fun definirToken(empresa: Long, id: Long, hash: String?, agora: Instant): Int =
		jdbc.sql("update funcionario set token_hash = :h, token_criado_em = :agora where id = :id and empresa_id = :e")
			.param("h", hash).param("agora", Colunas.gravar(agora)).param("id", id).param("e", empresa).update()

	/** Quem é o dono do link (busca pelo hash; o token mesmo nunca é salvo). Só funcionários ativos. */
	fun porToken(hash: String): Pair<Long, Long>? =
		jdbc.sql("select id, empresa_id from funcionario where token_hash = :h and ativo = true").param("h", hash)
			.query { rs, _ -> rs.getLong("empresa_id") to rs.getLong("id") }.optional().orElse(null)

	fun ausencias(empresa: Long): List<AusenciaLinha> =
		jdbc.sql("select * from ausencia where empresa_id = :e order by inicio").param("e", empresa).query { rs, _ ->
			AusenciaLinha(
				rs.getLong("id"), rs.getLong("funcionario_id"),
				Ausencia(TipoAusencia.valueOf(rs.getString("tipo")), Colunas.data(rs, "inicio"), Colunas.data(rs, "fim")),
				rs.getString("observacao"),
			)
		}.list()

	fun criarAusencia(empresa: Long, funcionario: Long, a: Ausencia, observacao: String?, agora: Instant): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql(
			"""insert into ausencia (empresa_id, funcionario_id, tipo, inicio, fim, observacao, criada_em)
			   values (:e, :f, :t, :i, :fim, :o, :agora)""",
		).param("e", empresa).param("f", funcionario).param("t", a.tipo.name).param("i", a.inicio).param("fim", a.fim)
			.param("o", observacao).param("agora", Colunas.gravar(agora)).update(chave, "id")
		return chave.key!!.toLong()
	}

	fun apagarAusencia(empresa: Long, id: Long): Int =
		jdbc.sql("delete from ausencia where id = :id and empresa_id = :e").param("id", id).param("e", empresa).update()

	private fun lerDias(texto: String): Set<DayOfWeek> =
		texto.split(",").mapNotNull { it.trim().toIntOrNull() }.filter { it in 1..7 }.map(DayOfWeek::of).toSet()

	private fun gravarDias(dias: Set<DayOfWeek>) = dias.map { it.value }.sorted().joinToString(",")
}

// ---------------------------------------------------------------------
// DTOs
// ---------------------------------------------------------------------

data class FuncionarioEntrada(
	@field:NotBlank(message = "Informe o nome.") @field:Size(max = 120) val nome: String,
	@field:NotEmpty(message = "Escolha pelo menos uma função.") val funcoes: Set<Long>,
	/** Carga semanal do contrato, em minutos (42 h = 2520). */
	@field:Min(60, message = "A carga mínima é 1 h.") @field:Max(2640, message = "A carga máxima é 44 h.") val cargaSemanalMin: Int,
	/** Só o dono informa salário. Para o gerente, deixe nulo. */
	@field:Min(0) @field:Max(100_000_000) val salarioCentavos: Long? = null,
	val menorDeIdade: Boolean = false,
	val aprendiz: Boolean = false,
	/** 1 = segunda ... 7 = domingo. */
	@field:Size(max = 7) val folgasPreferidas: Set<Int> = emptySet(),
)

data class AusenciaEntrada(
	@field:NotNull val tipo: TipoAusencia,
	@field:NotNull val inicio: LocalDate,
	/** Na licença-paternidade, pode ficar vazio: o sistema calcula pela lei. */
	val fim: LocalDate? = null,
	@field:Size(max = 200) val observacao: String? = null,
)

data class AusenciaSaida(
	val id: Long, val tipo: TipoAusencia, val rotulo: String, val inicio: LocalDate, val fim: LocalDate,
	val observacao: String?, val estabilidadeAte: LocalDate?,
) {
	companion object {
		fun de(a: AusenciaLinha) = AusenciaSaida(
			a.id, a.ausencia.tipo, a.ausencia.tipo.rotulo, a.ausencia.inicio, a.ausencia.fim, a.observacao,
			if (a.ausencia.tipo == TipoAusencia.LICENCA_PATERNIDADE) LicencaPaternidade.estabilidadeAte(a.ausencia) else null,
		)
	}
}

data class FuncionarioSaida(
	val id: Long,
	val nome: String,
	val funcoes: Set<Long>,
	val cargaSemanalMin: Int,
	val cargaEfetivaMin: Int,
	/** Nulo para o gerente: salário é dado sensível (LGPD: o mínimo necessário). */
	val salarioCentavos: Long?,
	val valorHoraCentavos: Long?,
	val menorDeIdade: Boolean,
	val aprendiz: Boolean,
	val folgasPreferidas: List<Int>,
	val ativo: Boolean,
	val temLink: Boolean,
	val ausencias: List<AusenciaSaida>,
	val alertas: List<String>,
)

data class LinkSaida(val link: String, val aviso: String)

// ---------------------------------------------------------------------
// Serviço
// ---------------------------------------------------------------------

@Service
class EquipeService(
	private val repo: EquipeRepositorio,
	private val operacao: OperacaoRepositorio,
	private val empresas: EmpresaRepositorio,
	private val relogio: Clock,
) {

	fun listar(eu: UsuarioLogado, incluirInativos: Boolean): List<FuncionarioSaida> {
		val ausencias = repo.ausencias(eu.empresaId).groupBy { it.funcionarioId }
		return repo.listar(eu.empresaId, incluirInativos).map { saida(eu, it, ausencias[it.id].orEmpty()) }
	}

	fun buscar(eu: UsuarioLogado, id: Long): FuncionarioSaida {
		val f = repo.buscar(eu.empresaId, id)
		return saida(eu, f, repo.ausencias(eu.empresaId).filter { it.funcionarioId == id })
	}

	@Transactional
	fun salvar(eu: UsuarioLogado, id: Long?, d: FuncionarioEntrada): FuncionarioSaida {
		if (!eu.ehDono && d.salarioCentavos != null) throw AccessDeniedException("Só o dono informa salário.")
		val minhasFuncoes = operacao.funcoes(eu.empresaId).map { it.id }.toSet()
		if (!minhasFuncoes.containsAll(d.funcoes)) throw NaoEncontradoException("Função não encontrada.")
		// CLT, art. 432: aprendiz trabalha até 6 h por dia (36 h na semana).
		if (d.aprendiz && d.cargaSemanalMin > 36 * 60) throw RegraNegocioException("Aprendiz trabalha no máximo 6 h por dia (36 h na semana).")
		val atual = id?.let { repo.buscar(eu.empresaId, it) }
		val cadastro = FuncionarioCadastro(
			id = id ?: 0,
			nome = d.nome.trim(),
			cargaSemanalMin = d.cargaSemanalMin,
			// O gerente edita sem ver o salário: o valor salvo continua o mesmo.
			salarioCentavos = d.salarioCentavos ?: atual?.salarioCentavos ?: 0,
			menorDeIdade = d.menorDeIdade,
			aprendiz = d.aprendiz,
			folgasPreferidas = regra { d.folgasPreferidas.map { require(it in 1..7) { "Dia da semana de 1 a 7." }; DayOfWeek.of(it) }.toSet() },
			ativo = true,
			funcoes = d.funcoes,
			temLink = false,
		)
		val salvo = repo.salvar(eu.empresaId, id, cadastro, relogio.instant())
		return buscar(eu, salvo)
	}

	@Transactional
	fun definirAtivo(eu: UsuarioLogado, id: Long, ativo: Boolean): FuncionarioSaida {
		if (repo.definirAtivo(eu.empresaId, id, ativo) == 0) throw NaoEncontradoException("Funcionário não encontrado.")
		// Desligado perde o link na hora.
		if (!ativo) repo.definirToken(eu.empresaId, id, null, relogio.instant())
		return buscar(eu, id)
	}

	/** Gera um link novo (o anterior para de funcionar). O token só aparece agora. */
	@Transactional
	fun gerarLink(eu: UsuarioLogado, id: Long): LinkSaida {
		val f = repo.buscar(eu.empresaId, id)
		if (!f.ativo) throw RegraNegocioException("Reative o funcionário antes de gerar o link.")
		val token = Tokens.novo()
		repo.definirToken(eu.empresaId, id, Tokens.hash(token), relogio.instant())
		return LinkSaida("/f/$token", "Guarde ou envie agora: por segurança, este link não aparece de novo. Gerar outro cancela este.")
	}

	@Transactional
	fun revogarLink(eu: UsuarioLogado, id: Long) {
		repo.buscar(eu.empresaId, id)
		repo.definirToken(eu.empresaId, id, null, relogio.instant())
	}

	@Transactional
	fun criarAusencia(eu: UsuarioLogado, funcionario: Long, d: AusenciaEntrada): AusenciaSaida {
		repo.buscar(eu.empresaId, funcionario)
		val empresa = empresas.buscar(eu.empresaId)
		val ausencia = regra {
			when {
				d.tipo == TipoAusencia.LICENCA_PATERNIDADE && d.fim == null -> LicencaPaternidade.ausencia(d.inicio, empresa.empresaCidada)
				d.fim == null -> throw RegraNegocioException("Informe até quando vai a ausência.")
				else -> Ausencia(d.tipo, d.inicio, d.fim)
			}
		}
		if (ausencia.inicio.until(ausencia.fim).toTotalMonths() > 6) throw RegraNegocioException("Cadastre ausências de até 6 meses por vez.")
		val conflito = repo.ausencias(eu.empresaId).any {
			it.funcionarioId == funcionario && !it.ausencia.fim.isBefore(ausencia.inicio) && !it.ausencia.inicio.isAfter(ausencia.fim)
		}
		if (conflito) throw RegraNegocioException("Já existe uma ausência nesse período.")
		val id = repo.criarAusencia(eu.empresaId, funcionario, ausencia, d.observacao?.trim()?.ifBlank { null }, relogio.instant())
		return AusenciaSaida.de(AusenciaLinha(id, funcionario, ausencia, d.observacao))
	}

	@Transactional
	fun apagarAusencia(eu: UsuarioLogado, id: Long) {
		if (repo.apagarAusencia(eu.empresaId, id) == 0) throw NaoEncontradoException("Ausência não encontrada.")
	}

	private fun saida(eu: UsuarioLogado, f: FuncionarioCadastro, ausencias: List<AusenciaLinha>): FuncionarioSaida {
		val hoje = LocalDate.now(relogio)
		val regime = TabelaJornada.vigenteEm(hoje)
		val efetiva = minOf(f.cargaSemanalMin, regime.tetoSemanalMin)
		val alertas = buildList {
			if (f.cargaSemanalMin > regime.tetoSemanalMin) {
				add("Contrato de ${formatarDuracao(f.cargaSemanalMin)}: o teto é ${regime.tetoHoras} h. Ajuste o contrato sem reduzir o salário.")
			}
			ausencias.filter { it.ausencia.tipo == TipoAusencia.LICENCA_PATERNIDADE }.forEach {
				val ate = LicencaPaternidade.estabilidadeAte(it.ausencia)
				if (!ate.isBefore(hoje)) add("Licença-paternidade: não pode ser dispensado sem justa causa até ${ate.dayOfMonth}/${ate.monthValue}/${ate.year}.")
			}
		}
		return FuncionarioSaida(
			id = f.id,
			nome = f.nome,
			funcoes = f.funcoes,
			cargaSemanalMin = f.cargaSemanalMin,
			cargaEfetivaMin = efetiva,
			salarioCentavos = if (eu.ehDono) f.salarioCentavos else null,
			valorHoraCentavos = if (eu.ehDono) Math.round(Custos.valorHoraCentavos(f.salarioCentavos, efetiva)) else null,
			menorDeIdade = f.menorDeIdade,
			aprendiz = f.aprendiz,
			folgasPreferidas = f.folgasPreferidas.map { it.value }.sorted(),
			ativo = f.ativo,
			temLink = f.temLink,
			ausencias = ausencias.map(AusenciaSaida::de),
			alertas = alertas,
		)
	}
}

// ---------------------------------------------------------------------
// Endereços
// ---------------------------------------------------------------------

@RestController
@RequestMapping("/api")
@Tag(name = "Equipe")
class EquipeController(private val servico: EquipeService) {

	@GetMapping("/funcionarios")
	fun listar(@AuthenticationPrincipal eu: UsuarioLogado, @RequestParam(defaultValue = "false") incluirInativos: Boolean) =
		servico.listar(eu, incluirInativos)

	@GetMapping("/funcionarios/{id}")
	fun buscar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.buscar(eu, id)

	@PostMapping("/funcionarios")
	@ResponseStatus(HttpStatus.CREATED)
	fun criar(@AuthenticationPrincipal eu: UsuarioLogado, @Valid @RequestBody d: FuncionarioEntrada) = servico.salvar(eu, null, d)

	@PutMapping("/funcionarios/{id}")
	fun atualizar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long, @Valid @RequestBody d: FuncionarioEntrada) = servico.salvar(eu, id, d)

	@PostMapping("/funcionarios/{id}/desativar")
	fun desativar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.definirAtivo(eu, id, false)

	@PostMapping("/funcionarios/{id}/ativar")
	fun ativar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.definirAtivo(eu, id, true)

	@PostMapping("/funcionarios/{id}/link")
	@Operation(summary = "Gera o link pessoal do funcionário (cancela o anterior)")
	fun gerarLink(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.gerarLink(eu, id)

	@DeleteMapping("/funcionarios/{id}/link")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun revogarLink(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.revogarLink(eu, id)

	@PostMapping("/funcionarios/{id}/ausencias")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Férias, atestado ou licença (a licença-paternidade calcula o fim pela Lei 15.371/2026)")
	fun criarAusencia(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long, @Valid @RequestBody d: AusenciaEntrada) =
		servico.criarAusencia(eu, id, d)

	@DeleteMapping("/ausencias/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun apagarAusencia(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.apagarAusencia(eu, id)
}
