package io.github.taylorhdrescher.folga.empresa

import io.github.taylorhdrescher.folga.comum.Colunas
import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.regras.Politica
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.jdbc.support.GeneratedKeyHolder
import org.springframework.security.core.GrantedAuthority
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.userdetails.UserDetails
import org.springframework.security.core.userdetails.UserDetailsService
import org.springframework.security.core.userdetails.UsernameNotFoundException
import org.springframework.stereotype.Repository
import org.springframework.stereotype.Service
import java.sql.ResultSet
import java.time.Instant

data class Empresa(
	val id: Long,
	val nome: String,
	val cidade: String,
	val uf: String,
	val comercio: Boolean,
	val acordoCompensacao: Boolean,
	val convencaoPermiteFeriado: Boolean,
	val abreEmFeriados: Boolean,
	val empresaCidada: Boolean,
	val demo: Boolean,
	val expiraEm: Instant?,
) {
	fun politica() = Politica(
		comercio = comercio,
		acordoCompensacao = acordoCompensacao,
		convencaoPermiteFeriado = convencaoPermiteFeriado,
		abreEmFeriados = abreEmFeriados,
	)
}

enum class Papel(val rotulo: String) {
	DONO("Dono"),
	GERENTE("Gerente");

	val autoridade: String get() = "ROLE_$name"
}

data class Usuario(
	val id: Long,
	val empresaId: Long,
	val nome: String,
	val email: String,
	val senhaHash: String,
	val papel: Papel,
	val ativo: Boolean,
)

/**
 * Quem está logado, guardado na sessão. Carrega o id da empresa: todo
 * serviço filtra por ele, e é isso que isola uma empresa da outra.
 */
class UsuarioLogado(u: Usuario) : UserDetails {
	val id: Long = u.id
	val empresaId: Long = u.empresaId
	val nome: String = u.nome
	val papel: Papel = u.papel
	private val email = u.email
	private val senhaHash = u.senhaHash
	private val ativo = u.ativo

	val ehDono: Boolean get() = papel == Papel.DONO

	override fun getAuthorities(): Collection<GrantedAuthority> = listOf(SimpleGrantedAuthority(papel.autoridade))
	override fun getPassword(): String = senhaHash
	override fun getUsername(): String = email
	override fun isEnabled(): Boolean = ativo

	companion object {
		private const val serialVersionUID = 1L
	}
}

@Repository
class EmpresaRepositorio(private val jdbc: JdbcClient) {

	private val mapear = { rs: ResultSet, _: Int ->
		Empresa(
			id = rs.getLong("id"),
			nome = rs.getString("nome"),
			cidade = rs.getString("cidade"),
			uf = rs.getString("uf"),
			comercio = rs.getBoolean("comercio"),
			acordoCompensacao = rs.getBoolean("acordo_compensacao"),
			convencaoPermiteFeriado = rs.getBoolean("convencao_permite_feriado"),
			abreEmFeriados = rs.getBoolean("abre_em_feriados"),
			empresaCidada = rs.getBoolean("empresa_cidada"),
			demo = rs.getBoolean("demo"),
			expiraEm = Colunas.instanteOuNulo(rs, "expira_em"),
		)
	}

	fun buscar(id: Long): Empresa =
		jdbc.sql("select * from empresa where id = :id").param("id", id).query(mapear).optional()
			.orElseThrow { NaoEncontradoException("Empresa não encontrada.") }

	fun criar(nome: String, cidade: String, uf: String, comercio: Boolean, demo: Boolean, expiraEm: Instant?, agora: Instant): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql(
			"""insert into empresa (nome, cidade, uf, comercio, demo, expira_em, criada_em)
			   values (:nome, :cidade, :uf, :comercio, :demo, :expira, :agora)""",
		)
			.param("nome", nome).param("cidade", cidade).param("uf", uf).param("comercio", comercio)
			.param("demo", demo).param("expira", Colunas.gravar(expiraEm)).param("agora", Colunas.gravar(agora))
			.update(chave, "id")
		return chave.key!!.toLong()
	}

	fun atualizar(e: Empresa) {
		jdbc.sql(
			"""update empresa set nome = :nome, cidade = :cidade, uf = :uf, comercio = :comercio,
			   acordo_compensacao = :acordo, convencao_permite_feriado = :convencao,
			   abre_em_feriados = :abre, empresa_cidada = :cidada
			   where id = :id""",
		)
			.param("nome", e.nome).param("cidade", e.cidade).param("uf", e.uf).param("comercio", e.comercio)
			.param("acordo", e.acordoCompensacao).param("convencao", e.convencaoPermiteFeriado)
			.param("abre", e.abreEmFeriados).param("cidada", e.empresaCidada).param("id", e.id)
			.update()
	}

	/** Apaga as demonstrações vencidas (o banco apaga o resto em cascata). */
	fun apagarDemosVencidas(agora: Instant): Int =
		jdbc.sql("delete from empresa where demo = true and expira_em < :agora").param("agora", Colunas.gravar(agora)).update()
}

@Repository
class UsuarioRepositorio(private val jdbc: JdbcClient) {

	private val mapear = { rs: ResultSet, _: Int ->
		Usuario(
			id = rs.getLong("id"),
			empresaId = rs.getLong("empresa_id"),
			nome = rs.getString("nome"),
			email = rs.getString("email"),
			senhaHash = rs.getString("senha_hash"),
			papel = Papel.valueOf(rs.getString("papel")),
			ativo = rs.getBoolean("ativo"),
		)
	}

	fun porEmail(email: String): Usuario? =
		jdbc.sql("select * from usuario where email = :email").param("email", email.trim().lowercase()).query(mapear).optional().orElse(null)

	fun buscar(empresaId: Long, id: Long): Usuario =
		jdbc.sql("select * from usuario where id = :id and empresa_id = :empresa")
			.param("id", id).param("empresa", empresaId).query(mapear).optional()
			.orElseThrow { NaoEncontradoException("Usuário não encontrado.") }

	fun daEmpresa(empresaId: Long): List<Usuario> =
		jdbc.sql("select * from usuario where empresa_id = :empresa order by papel, nome").param("empresa", empresaId).query(mapear).list()

	fun emailExiste(email: String): Boolean =
		jdbc.sql("select count(*) from usuario where email = :email").param("email", email.trim().lowercase()).query(Long::class.java).single() > 0

	fun criar(empresaId: Long, nome: String, email: String, senhaHash: String, papel: Papel, agora: Instant): Long {
		val chave = GeneratedKeyHolder()
		jdbc.sql(
			"""insert into usuario (empresa_id, nome, email, senha_hash, papel, ativo, criado_em)
			   values (:empresa, :nome, :email, :senha, :papel, true, :agora)""",
		)
			.param("empresa", empresaId).param("nome", nome).param("email", email.trim().lowercase())
			.param("senha", senhaHash).param("papel", papel.name).param("agora", Colunas.gravar(agora))
			.update(chave, "id")
		return chave.key!!.toLong()
	}

	fun definirAtivo(empresaId: Long, id: Long, ativo: Boolean): Int =
		jdbc.sql("update usuario set ativo = :ativo where id = :id and empresa_id = :empresa")
			.param("ativo", ativo).param("id", id).param("empresa", empresaId).update()
}

/** O Spring Security pergunta aqui "quem é esse e-mail?" na hora do login. */
@Service
class UsuarioDetailsService(private val usuarios: UsuarioRepositorio) : UserDetailsService {
	override fun loadUserByUsername(email: String): UserDetails =
		usuarios.porEmail(email)?.let(::UsuarioLogado) ?: throw UsernameNotFoundException("E-mail não cadastrado.")
}
