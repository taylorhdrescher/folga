package io.github.taylorhdrescher.folga.escala

import io.github.taylorhdrescher.folga.comum.Colunas
import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.equipe.EquipeRepositorio
import io.github.taylorhdrescher.folga.empresa.EmpresaRepositorio
import io.github.taylorhdrescher.folga.operacao.OperacaoRepositorio
import io.github.taylorhdrescher.folga.operacao.OperacaoService
import io.github.taylorhdrescher.folga.regras.Alocacao
import io.github.taylorhdrescher.folga.regras.Contexto
import io.github.taylorhdrescher.folga.regras.Periodo
import io.github.taylorhdrescher.folga.regras.Turno
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import java.sql.ResultSet
import java.time.Instant
import java.time.LocalDate

enum class StatusEscala { RASCUNHO, PUBLICADA, SUBSTITUIDA }

data class EscalaLinha(
	val id: Long,
	val empresaId: Long,
	val inicio: LocalDate,
	val semanas: Int,
	val versao: Int,
	val status: StatusEscala,
	val origemId: Long?,
	val motivo: String?,
	val nota: Int?,
	val criadaEm: Instant,
	val criadaPor: String,
	val publicadaEm: Instant?,
	val publicadaPor: String?,
) {
	val periodo: Periodo get() = Periodo(inicio, semanas)
	val fim: LocalDate get() = periodo.fim
}

@Repository
class EscalaRepositorio(private val jdbc: JdbcClient, private val template: JdbcTemplate) {

	private val mapear = { rs: ResultSet, _: Int ->
		EscalaLinha(
			id = rs.getLong("id"),
			empresaId = rs.getLong("empresa_id"),
			inicio = Colunas.data(rs, "inicio"),
			semanas = rs.getInt("semanas"),
			versao = rs.getInt("versao"),
			status = StatusEscala.valueOf(rs.getString("status")),
			origemId = rs.getLong("origem_id").takeIf { !rs.wasNull() },
			motivo = rs.getString("motivo"),
			nota = rs.getInt("nota").takeIf { !rs.wasNull() },
			criadaEm = Colunas.instante(rs, "criada_em"),
			criadaPor = rs.getString("criada_por"),
			publicadaEm = Colunas.instanteOuNulo(rs, "publicada_em"),
			publicadaPor = rs.getString("publicada_por"),
		)
	}

	fun buscar(empresa: Long, id: Long): EscalaLinha =
		jdbc.sql("select * from escala where id = :id and empresa_id = :e").param("id", id).param("e", empresa)
			.query(mapear).optional().orElseThrow { NaoEncontradoException("Escala não encontrada.") }

	fun listar(empresa: Long): List<EscalaLinha> =
		jdbc.sql("select * from escala where empresa_id = :e order by inicio desc, versao desc").param("e", empresa).query(mapear).list()

	fun versoes(empresa: Long, inicio: LocalDate): List<EscalaLinha> =
		jdbc.sql("select * from escala where empresa_id = :e and inicio = :i order by versao desc")
			.param("e", empresa).param("i", inicio).query(mapear).list()

	/** Escalas vivas (rascunho ou publicada): as substituídas são só histórico. */
	fun vivas(empresa: Long): List<EscalaLinha> =
		jdbc.sql("select * from escala where empresa_id = :e and status <> 'SUBSTITUIDA' order by inicio").param("e", empresa).query(mapear).list()

	/** A escala publicada que cobre uma data (no máximo uma, porque períodos vivos não se sobrepõem). */
	fun publicadaEm(empresa: Long, data: LocalDate): EscalaLinha? =
		vivas(empresa).firstOrNull { it.status == StatusEscala.PUBLICADA && it.periodo.contem(data) }

	fun proximaVersao(empresa: Long, inicio: LocalDate): Int =
		jdbc.sql("select coalesce(max(versao), 0) from escala where empresa_id = :e and inicio = :i")
			.param("e", empresa).param("i", inicio).query(Int::class.java).single() + 1

	fun criar(
		empresa: Long, inicio: LocalDate, semanas: Int, versao: Int, status: StatusEscala, origem: Long?,
		motivo: String?, nota: Int?, agora: Instant, por: String,
	): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql(
			"""insert into escala (empresa_id, inicio, semanas, versao, status, origem_id, motivo, nota, criada_em, criada_por, publicada_em, publicada_por)
			   values (:e, :i, :s, :v, :st, :o, :m, :n, :agora, :por, :pubEm, :pubPor)""",
		)
			.param("e", empresa).param("i", inicio).param("s", semanas).param("v", versao).param("st", status.name)
			.param("o", origem).param("m", motivo).param("n", nota).param("agora", Colunas.gravar(agora)).param("por", por)
			.param("pubEm", if (status == StatusEscala.PUBLICADA) Colunas.gravar(agora) else null)
			.param("pubPor", if (status == StatusEscala.PUBLICADA) por else null)
			.update(chave, "id")
		return chave.key!!.toLong()
	}

	fun publicar(empresa: Long, id: Long, agora: Instant, por: String, nota: Int) {
		jdbc.sql("update escala set status = 'PUBLICADA', publicada_em = :agora, publicada_por = :por, nota = :n where id = :id and empresa_id = :e")
			.param("agora", Colunas.gravar(agora)).param("por", por).param("n", nota).param("id", id).param("e", empresa).update()
	}

	fun substituirPublicadas(empresa: Long, inicio: LocalDate, exceto: Long) {
		jdbc.sql("update escala set status = 'SUBSTITUIDA' where empresa_id = :e and inicio = :i and status = 'PUBLICADA' and id <> :id")
			.param("e", empresa).param("i", inicio).param("id", exceto).update()
	}

	fun definirNota(id: Long, nota: Int) {
		jdbc.sql("update escala set nota = :n where id = :id").param("n", nota).param("id", id).update()
	}

	fun apagar(empresa: Long, id: Long): Int =
		jdbc.sql("delete from escala where id = :id and empresa_id = :e and status = 'RASCUNHO'").param("id", id).param("e", empresa).update()

	fun alocacoes(escalaId: Long): List<Alocacao> =
		jdbc.sql("select * from alocacao where escala_id = :id order by data, funcionario_id").param("id", escalaId).query { rs, _ ->
			Alocacao(
				rs.getLong("funcionario_id"),
				Colunas.data(rs, "data"),
				rs.getLong("funcao_id"),
				Turno(Colunas.hora(rs, "inicio"), Colunas.hora(rs, "fim"), Colunas.horaOuNulo(rs, "intervalo_inicio"), rs.getInt("intervalo_min")),
			)
		}.list()

	/** Troca todos os turnos de uma escala de uma vez (em lote: um ida e volta ao banco). */
	fun substituirAlocacoes(escalaId: Long, alocacoes: List<Alocacao>) {
		jdbc.sql("delete from alocacao where escala_id = :id").param("id", escalaId).update()
		template.batchUpdate(
			"""insert into alocacao (escala_id, funcionario_id, funcao_id, data, inicio, fim, intervalo_inicio, intervalo_min)
			   values (?, ?, ?, ?, ?, ?, ?, ?)""",
			alocacoes.map { a ->
				arrayOf<Any?>(escalaId, a.funcionarioId, a.funcaoId, a.data, a.turno.inicio, a.turno.fim, a.turno.intervaloInicio, a.turno.intervaloMin)
			},
		)
	}
}

/**
 * Monta o [Contexto] das regras a partir do banco: equipe ativa com
 * ausências, cobertura, feriados (nacionais + locais), escolhas da empresa
 * e os 7 dias anteriores da escala publicada (histórico).
 */
@Service
class ContextoService(
	private val empresas: EmpresaRepositorio,
	private val equipe: EquipeRepositorio,
	private val operacao: OperacaoRepositorio,
	private val operacaoService: OperacaoService,
	private val escalas: EscalaRepositorio,
) {
	fun montar(empresaId: Long, periodo: Periodo): Contexto {
		val empresa = empresas.buscar(empresaId)
		val ausencias = equipe.ausencias(empresaId).groupBy({ it.funcionarioId }, { it.ausencia })
		val funcionarios = equipe.listar(empresaId, incluirInativos = false).map { it.paraRegras(ausencias[it.id].orEmpty()) }
		return Contexto(
			periodo = periodo,
			funcionarios = funcionarios.associateBy { it.id },
			demandas = operacao.cobertura(empresaId).map { it.demanda },
			feriados = operacaoService.feriadosEntre(empresaId, periodo.inicio, periodo.fim),
			politica = empresa.politica(),
			historico = historico(empresaId, periodo.inicio),
		)
	}

	fun modelos(empresaId: Long): List<Turno> = operacao.modelos(empresaId).map { it.turno }.distinct()

	private fun historico(empresaId: Long, inicio: LocalDate): List<Alocacao> {
		val anterior = escalas.publicadaEm(empresaId, inicio.minusDays(1)) ?: return emptyList()
		val desde = inicio.minusDays(7)
		return escalas.alocacoes(anterior.id).filter { !it.data.isBefore(desde) && it.data.isBefore(inicio) }
	}
}
