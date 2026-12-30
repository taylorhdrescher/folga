package io.github.taylorhdrescher.folga.empresa

import io.github.taylorhdrescher.folga.comum.RegraNegocioException
import io.github.taylorhdrescher.folga.regras.TabelaJornada
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import jakarta.validation.constraints.Email
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Pattern
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.csrf.CsrfToken
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.LocalDate

// ---------------------------------------------------------------------
// Entrada e saída da API (DTOs)
// ---------------------------------------------------------------------

data class CadastroEntrada(
	@field:NotBlank(message = "Informe o nome do negócio.") @field:Size(max = 120) val nomeEmpresa: String,
	@field:NotBlank(message = "Informe a cidade.") @field:Size(max = 80) val cidade: String,
	@field:Pattern(regexp = "[A-Za-z]{2}", message = "Use a sigla do estado (ex.: SP).") val uf: String,
	val comercio: Boolean = true,
	@field:NotBlank(message = "Informe seu nome.") @field:Size(max = 120) val nome: String,
	@field:NotBlank(message = "Informe seu e-mail.") @field:Email(message = "E-mail inválido.") @field:Size(max = 160) val email: String,
	@field:Size(min = 10, max = 72, message = "A senha precisa ter de 10 a 72 caracteres.") val senha: String,
)

data class PoliticaEntrada(
	@field:NotBlank @field:Size(max = 120) val nome: String,
	@field:NotBlank @field:Size(max = 80) val cidade: String,
	@field:Pattern(regexp = "[A-Za-z]{2}", message = "Use a sigla do estado (ex.: SP).") val uf: String,
	val comercio: Boolean,
	val acordoCompensacao: Boolean,
	val convencaoPermiteFeriado: Boolean,
	val abreEmFeriados: Boolean,
	val empresaCidada: Boolean,
)

data class GerenteEntrada(
	@field:NotBlank(message = "Informe o nome.") @field:Size(max = 120) val nome: String,
	@field:NotBlank(message = "Informe o e-mail.") @field:Email(message = "E-mail inválido.") val email: String,
	@field:Size(min = 10, max = 72, message = "A senha precisa ter de 10 a 72 caracteres.") val senha: String,
)

data class EmpresaSaida(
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
) {
	companion object {
		fun de(e: Empresa) = EmpresaSaida(e.id, e.nome, e.cidade, e.uf, e.comercio, e.acordoCompensacao, e.convencaoPermiteFeriado, e.abreEmFeriados, e.empresaCidada, e.demo)
	}
}

data class UsuarioSaida(val id: Long, val nome: String, val email: String, val papel: Papel, val ativo: Boolean) {
	companion object {
		fun de(u: Usuario) = UsuarioSaida(u.id, u.nome, u.email, u.papel, u.ativo)
	}
}

data class RegimeSaida(val desde: LocalDate, val tetoHoras: Int, val folgasSemanais: Int, val nome: String, val fonte: String, val conferido: Boolean)

data class EuSaida(val usuario: UsuarioSaida, val empresa: EmpresaSaida, val regimeAtual: RegimeSaida, val proximoRegime: RegimeSaida?, val hoje: LocalDate)

fun regimeSaida(r: io.github.taylorhdrescher.folga.regras.RegimeJornada) =
	RegimeSaida(r.desde, r.tetoHoras, r.folgasSemanais, r.nome, r.fonte, r.conferido)

// ---------------------------------------------------------------------
// Regras
// ---------------------------------------------------------------------

@Service
class EmpresaService(
	private val empresas: EmpresaRepositorio,
	private val usuarios: UsuarioRepositorio,
	private val senhas: PasswordEncoder,
	private val relogio: Clock,
) {
	@Transactional
	fun cadastrar(d: CadastroEntrada): Usuario {
		if (usuarios.emailExiste(d.email)) throw RegraNegocioException("Esse e-mail já tem cadastro. Entre com a sua senha.")
		val agora = relogio.instant()
		val empresa = empresas.criar(d.nomeEmpresa.trim(), d.cidade.trim(), d.uf.uppercase(), d.comercio, demo = false, expiraEm = null, agora = agora)
		val id = usuarios.criar(empresa, d.nome.trim(), d.email, senhas.encode(d.senha)!!, Papel.DONO, agora)
		return usuarios.buscar(empresa, id)
	}

	fun buscar(empresaId: Long) = empresas.buscar(empresaId)

	@Transactional
	fun atualizar(empresaId: Long, d: PoliticaEntrada): Empresa {
		val atual = empresas.buscar(empresaId)
		empresas.atualizar(
			atual.copy(
				nome = d.nome.trim(), cidade = d.cidade.trim(), uf = d.uf.uppercase(), comercio = d.comercio,
				acordoCompensacao = d.acordoCompensacao, convencaoPermiteFeriado = d.convencaoPermiteFeriado,
				abreEmFeriados = d.abreEmFeriados, empresaCidada = d.empresaCidada,
			),
		)
		return empresas.buscar(empresaId)
	}

	@Transactional
	fun criarGerente(empresaId: Long, d: GerenteEntrada): Usuario {
		if (usuarios.emailExiste(d.email)) throw RegraNegocioException("Esse e-mail já tem cadastro.")
		val id = usuarios.criar(empresaId, d.nome.trim(), d.email, senhas.encode(d.senha)!!, Papel.GERENTE, relogio.instant())
		return usuarios.buscar(empresaId, id)
	}

	@Transactional
	fun definirAtivo(eu: UsuarioLogado, id: Long, ativo: Boolean): Usuario {
		if (id == eu.id) throw RegraNegocioException("Você não pode desativar a própria conta.")
		val alvo = usuarios.buscar(eu.empresaId, id)
		if (alvo.papel == Papel.DONO) throw RegraNegocioException("A conta do dono não pode ser desativada.")
		usuarios.definirAtivo(eu.empresaId, id, ativo)
		return usuarios.buscar(eu.empresaId, id)
	}

	fun hoje(): LocalDate = LocalDate.now(relogio)

	fun eu(u: Usuario): EuSaida {
		val hoje = hoje()
		return EuSaida(
			usuario = UsuarioSaida.de(u),
			empresa = EmpresaSaida.de(empresas.buscar(u.empresaId)),
			regimeAtual = regimeSaida(TabelaJornada.vigenteEm(hoje)),
			proximoRegime = TabelaJornada.proximoDepois(hoje)?.let(::regimeSaida),
			hoje = hoje,
		)
	}
}

/** Login feito pelo próprio código (depois do cadastro e na demo). */
@Component
class Sessoes(private val contextos: SecurityContextRepository) {
	fun entrar(usuario: Usuario, req: HttpServletRequest, res: HttpServletResponse) {
		val logado = UsuarioLogado(usuario)
		val contexto = SecurityContextHolder.createEmptyContext()
		contexto.authentication = UsernamePasswordAuthenticationToken.authenticated(logado, null, logado.authorities)
		SecurityContextHolder.setContext(contexto)
		// Troca o id da sessão ao logar: protege contra "session fixation".
		if (req.getSession(false) != null) req.changeSessionId() else req.getSession(true)
		contextos.saveContext(contexto, req, res)
	}
}

// ---------------------------------------------------------------------
// Endereços
// ---------------------------------------------------------------------

/** Login (POST /api/auth/login) e saída (POST /api/auth/sair) ficam no SecurityConfig. */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Autenticação")
class AuthController(
	private val servico: EmpresaService,
	private val usuarios: UsuarioRepositorio,
	private val sessoes: Sessoes,
) {
	@GetMapping("/csrf")
	@Operation(summary = "Gera o token anti-CSRF (o site devolve no cabeçalho X-XSRF-TOKEN)")
	fun csrf(token: CsrfToken) = mapOf("headerName" to token.headerName, "token" to token.token)

	@PostMapping("/cadastro")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Cria o negócio com a pessoa dona e já entra")
	fun cadastrar(@Valid @RequestBody d: CadastroEntrada, req: HttpServletRequest, res: HttpServletResponse): EuSaida {
		val dono = servico.cadastrar(d)
		sessoes.entrar(dono, req, res)
		return servico.eu(dono)
	}

	@GetMapping("/eu")
	@Operation(summary = "Quem está logado, de qual empresa, e o regime de jornada de hoje")
	fun eu(@AuthenticationPrincipal eu: UsuarioLogado): EuSaida = servico.eu(usuarios.buscar(eu.empresaId, eu.id))

}

@RestController
@RequestMapping("/api/empresa")
@Tag(name = "Empresa")
class EmpresaController(private val servico: EmpresaService) {

	@GetMapping
	fun buscar(@AuthenticationPrincipal eu: UsuarioLogado) = EmpresaSaida.de(servico.buscar(eu.empresaId))

	@PutMapping
	@PreAuthorize("hasRole('DONO')")
	@Operation(summary = "Dados e escolhas que mudam as regras (comércio, acordo de compensação, feriados)")
	fun atualizar(@AuthenticationPrincipal eu: UsuarioLogado, @Valid @RequestBody d: PoliticaEntrada) =
		EmpresaSaida.de(servico.atualizar(eu.empresaId, d))
}

@RestController
@RequestMapping("/api/usuarios")
@Tag(name = "Equipe de gestão")
@PreAuthorize("hasRole('DONO')")
class UsuarioController(private val servico: EmpresaService, private val usuarios: UsuarioRepositorio) {

	@GetMapping
	fun listar(@AuthenticationPrincipal eu: UsuarioLogado) = usuarios.daEmpresa(eu.empresaId).map(UsuarioSaida::de)

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Cria uma conta de gerente (monta escalas, não vê salários)")
	fun criar(@AuthenticationPrincipal eu: UsuarioLogado, @Valid @RequestBody d: GerenteEntrada) =
		UsuarioSaida.de(servico.criarGerente(eu.empresaId, d))

	@PostMapping("/{id}/desativar")
	fun desativar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = UsuarioSaida.de(servico.definirAtivo(eu, id, false))

	@PostMapping("/{id}/ativar")
	fun ativar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = UsuarioSaida.de(servico.definirAtivo(eu, id, true))
}
