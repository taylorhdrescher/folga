package io.github.taylorhdrescher.folga.comum

import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Info
import jakarta.servlet.FilterChain
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.Ordered
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.http.HttpStatus
import org.springframework.http.MediaType
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.crypto.factory.PasswordEncoderFactories
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.security.web.SecurityFilterChain
import org.springframework.security.web.authentication.HttpStatusEntryPoint
import org.springframework.security.web.authentication.logout.HttpStatusReturningLogoutSuccessHandler
import org.springframework.security.web.context.HttpSessionSecurityContextRepository
import org.springframework.security.web.context.SecurityContextRepository
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy
import org.springframework.stereotype.Component
import org.springframework.web.filter.OncePerRequestFilter
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap

/**
 * Regras de segurança da API. Tudo começa fechado e só abrimos o necessário.
 *
 * Duas camadas para os papéis: aqui, por endereço, e em cada método com
 * @PreAuthorize. Se uma for esquecida, a outra segura.
 *
 * - DONO: tudo, inclusive salários, custos e a equipe de gestão.
 * - GERENTE: monta e publica escalas, cuida da equipe, mas não vê salário.
 * - Funcionário: não tem conta; entra só pelo link secreto dele.
 */
@Configuration
@EnableMethodSecurity
class SecurityConfig {

	@Bean
	fun filtros(http: HttpSecurity, contextos: SecurityContextRepository): SecurityFilterChain {
		http
			.authorizeHttpRequests {
				it.requestMatchers(HttpMethod.GET, "/api/auth/csrf").permitAll()
					.requestMatchers(HttpMethod.POST, "/api/auth/cadastro", "/api/demo").permitAll()
					// Link do funcionário: quem tem o link vê a própria escala.
					.requestMatchers("/api/publico/**").permitAll()
					.requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
					.requestMatchers("/error").permitAll()
					// Só o dono: dinheiro e quem administra.
					.requestMatchers("/api/usuarios", "/api/usuarios/**", "/api/simulacoes/**").hasRole("DONO")
					.requestMatchers(HttpMethod.GET, "/api/escalas/*/custos").hasRole("DONO")
					.requestMatchers(HttpMethod.PUT, "/api/empresa").hasRole("DONO")
					.requestMatchers("/api/**").authenticated()
					.anyRequest().denyAll()
			}
			// CSRF no modo SPA: token num cookie legível (XSRF-TOKEN) que o site
			// devolve no cabeçalho X-XSRF-TOKEN. Outro site não lê esse cookie,
			// então não consegue forjar pedidos em nome de quem está logado.
			.csrf { it.spa() }
			.securityContext { it.securityContextRepository(contextos) }
			.formLogin {
				it.loginProcessingUrl("/api/auth/login")
					.usernameParameter("email")
					.passwordParameter("senha")
					.successHandler { _, res, _ -> res.status = HttpStatus.NO_CONTENT.value() }
					// Mesma resposta para e-mail que não existe e senha errada.
					.failureHandler { _, res, _ -> problema(res, 401, "Login inválido", "E-mail ou senha incorretos.") }
			}
			.logout {
				it.logoutUrl("/api/auth/sair")
					.logoutSuccessHandler(HttpStatusReturningLogoutSuccessHandler(HttpStatus.NO_CONTENT))
			}
			.exceptionHandling {
				it.authenticationEntryPoint(HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
					.accessDeniedHandler { _, res, _ ->
						problema(res, 403, "Pedido recusado", "Pedido sem permissão ou sessão expirada. Recarregue a página.")
					}
			}
			.headers {
				it.referrerPolicy { r -> r.policy(ReferrerPolicy.NO_REFERRER) }
					.permissionsPolicyHeader { p -> p.policy("camera=(), microphone=(), geolocation=()") }
			}
		return http.build()
	}

	@Bean
	fun securityContextRepository(): SecurityContextRepository = HttpSessionSecurityContextRepository()

	/** BCrypt, com prefixo {bcrypt} para poder trocar de algoritmo no futuro. */
	@Bean
	fun passwordEncoder(): PasswordEncoder = PasswordEncoderFactories.createDelegatingPasswordEncoder()

	@Bean
	fun openApi(): OpenAPI = OpenAPI().info(
		Info().title("Folga API").version("0.1").description("Escala 5x2 do pequeno comércio, conferida contra a lei."),
	)
}

/** Escreve uma resposta de erro no formato Problem Details (RFC 9457). */
fun problema(res: HttpServletResponse, status: Int, titulo: String, detalhe: String) {
	res.status = status
	res.contentType = MediaType.APPLICATION_PROBLEM_JSON_VALUE
	res.characterEncoding = "UTF-8"
	val json = """{"title":"${titulo.replace("\"", "'")}","status":$status,"detail":"${detalhe.replace("\"", "'")}"}"""
	res.writer.write(json)
}

/**
 * Limite de tentativas por IP (janela fixa de 1 minuto):
 * - login: contra robô testando senhas (força bruta);
 * - cadastro e demo: contra robô criando contas em massa;
 * - link do funcionário: contra robô "chutando" links;
 * - gerar escala e simular: são contas pesadas para o servidor.
 *
 * Limitação: o contador fica na memória, então vale por servidor. Com
 * várias instâncias, o lugar certo seria um Redis.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
class RateLimitFilter(props: FolgaProperties, private val relogio: Clock) : OncePerRequestFilter() {

	private data class Regra(val nome: String, val metodo: String?, val padrao: Regex, val limite: Int)

	private data class Janela(val inicio: Long, val contagem: Int)

	private val regras = with(props.limites) {
		listOf(
			Regra("login", "POST", Regex("^/api/auth/login$"), loginPorMinuto),
			Regra("cadastro", "POST", Regex("^/api/auth/cadastro$"), cadastroPorMinuto),
			Regra("demo", "POST", Regex("^/api/demo$"), demoPorMinuto),
			Regra("portal", null, Regex("^/api/publico/.*"), portalPorMinuto),
			Regra("gerar", "POST", Regex("^/api/(escalas|escalas/\\d+/regerar|simulacoes/.*)$"), geracaoPorMinuto),
		)
	}
	private val janelas = ConcurrentHashMap<String, Janela>()

	override fun doFilterInternal(req: HttpServletRequest, res: HttpServletResponse, chain: FilterChain) {
		for (regra in regras) {
			val casa = (regra.metodo == null || regra.metodo == req.method) && regra.padrao.matches(req.requestURI)
			if (casa && !consumir(regra, req.remoteAddr)) {
				res.setHeader("Retry-After", "60")
				problema(res, 429, "Muitas tentativas", "Muitas tentativas seguidas. Espere um minuto e tente de novo.")
				return
			}
		}
		chain.doFilter(req, res)
	}

	private fun consumir(regra: Regra, ip: String): Boolean {
		val agora = relogio.millis()
		if (janelas.size > 20_000) janelas.values.removeIf { agora - it.inicio >= 60_000 }
		val janela = janelas.compute("${regra.nome}|$ip") { _, atual ->
			if (atual == null || agora - atual.inicio >= 60_000) Janela(agora, 1) else atual.copy(contagem = atual.contagem + 1)
		}!!
		return janela.contagem <= regra.limite
	}

	/** Os testes usam para começar cada cenário do zero. */
	fun zerar() = janelas.clear()
}
