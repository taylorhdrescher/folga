package io.github.taylorhdrescher.folga

import com.jayway.jsonpath.JsonPath
import io.github.taylorhdrescher.folga.comum.RateLimitFilter
import org.junit.jupiter.api.BeforeEach
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.test.context.TestConfiguration
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Import
import org.springframework.context.annotation.Primary
import org.springframework.http.MediaType
import org.springframework.mock.web.MockHttpSession
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf
import org.springframework.test.context.ActiveProfiles
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders
import java.nio.charset.StandardCharsets
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Relógio controlado pelos testes: começa numa quarta-feira fixa (já no
 * regime de 42 h) e dá para "adiantar" o tempo.
 */
class RelogioTeste : Clock() {
	private val agora = AtomicReference<Instant>()

	init {
		voltarAoInicio()
	}

	fun voltarAoInicio() = agora.set(INICIO.atZone(FUSO).toInstant())

	fun adiantar(quanto: Duration) {
		agora.updateAndGet { it.plus(quanto) }
	}

	override fun getZone(): ZoneId = FUSO
	override fun withZone(zone: ZoneId): Clock = this
	override fun instant(): Instant = agora.get()

	companion object {
		val FUSO: ZoneId = ZoneId.of("America/Sao_Paulo")
		val INICIO: LocalDateTime = LocalDateTime.of(2027, 1, 6, 9, 0)

		/** A segunda-feira da semana do INICIO. */
		val SEGUNDA: LocalDate = LocalDate.of(2027, 1, 4)
	}
}

@TestConfiguration
class ConfigTeste {
	@Bean
	@Primary
	fun relogioTeste() = RelogioTeste()
}

/**
 * Base dos testes de API: sobe a aplicação inteira e faz pedidos HTTP de
 * verdade (MockMvc), como o site faria. Cada teste cria a PRÓPRIA
 * empresa, então os testes não interferem uns nos outros.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ConfigTeste::class)
abstract class ApiTeste {

	@Autowired
	protected lateinit var mvc: MockMvc

	@Autowired
	protected lateinit var relogio: RelogioTeste

	@Autowired
	private lateinit var limites: RateLimitFilter

	@BeforeEach
	fun prepararBase() {
		relogio.voltarAoInicio()
		limites.zerar()
	}

	data class Resposta(val status: Int, val corpo: String) {
		fun esperar(esperado: Int): Resposta {
			if (status != esperado) throw AssertionError("Esperava $esperado e veio $status: $corpo")
			return this
		}

		fun <T> ler(caminho: String): T = JsonPath.read(corpo, caminho)
		fun numero(caminho: String): Long = (JsonPath.read<Any>(corpo, caminho) as Number).toLong()
		fun texto(caminho: String): String = JsonPath.read<Any>(corpo, caminho).toString()
		fun lista(caminho: String): List<Any?> = JsonPath.read(corpo, caminho)
	}

	inner class Sessao(val sessao: MockHttpSession?) {
		fun get(caminho: String) = fazer(MockMvcRequestBuilders.get(caminho))
		fun post(caminho: String, json: String? = null) = fazer(
			MockMvcRequestBuilders.post(caminho).with(csrf()).also { if (json != null) it.contentType(MediaType.APPLICATION_JSON).content(json) },
		)
		fun put(caminho: String, json: String) = fazer(MockMvcRequestBuilders.put(caminho).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
		fun delete(caminho: String) = fazer(MockMvcRequestBuilders.delete(caminho).with(csrf()))

		fun fazer(pedido: AbstractMockHttpServletRequestBuilder<*>): Resposta {
			if (sessao != null) pedido.session(sessao)
			val r = mvc.perform(pedido).andReturn()
			return Resposta(r.response.status, r.response.getContentAsString(StandardCharsets.UTF_8))
		}
	}

	protected fun anonimo() = Sessao(null)

	/** Empresa nova com a pessoa dona logada. */
	protected fun novaEmpresa(nome: String = "Lanchonete Teste"): Sessao {
		val email = "dono${CONTADOR.incrementAndGet()}-${UUID.randomUUID()}@teste.local"
		val r = mvc.perform(
			MockMvcRequestBuilders.post("/api/auth/cadastro").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(
				"""{"nomeEmpresa":"$nome","cidade":"Campinas","uf":"SP","comercio":true,"nome":"Dona Teste","email":"$email","senha":"$SENHA"}""",
			),
		).andReturn()
		if (r.response.status != 201) throw AssertionError("Cadastro falhou: ${r.response.contentAsString}")
		return Sessao(r.request.getSession(false) as MockHttpSession)
	}

	/** Gerente criado pela dona, já logado. */
	protected fun gerente(dono: Sessao): Sessao {
		val email = "gerente${CONTADOR.incrementAndGet()}-${UUID.randomUUID()}@teste.local"
		dono.post("/api/usuarios", """{"nome":"Gerente Teste","email":"$email","senha":"$SENHA"}""").esperar(201)
		return login(email, SENHA).also { if (it.second != 204) throw AssertionError("Login falhou: ${it.second}") }.first
	}

	protected fun login(email: String, senha: String): Pair<Sessao, Int> {
		val r = mvc.perform(MockMvcRequestBuilders.post("/api/auth/login").with(csrf()).param("email", email).param("senha", senha)).andReturn()
		return Sessao(r.request.getSession(false) as MockHttpSession?) to r.response.status
	}

	protected fun entrarNaDemo(papel: String = "DONO"): Pair<Sessao, Resposta> {
		val r = mvc.perform(MockMvcRequestBuilders.post("/api/demo").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""{"papel":"$papel"}""")).andReturn()
		val resposta = Resposta(r.response.status, r.response.getContentAsString(StandardCharsets.UTF_8)).esperar(201)
		return Sessao(r.request.getSession(false) as MockHttpSession) to resposta
	}

	// ---------------- Atalhos do domínio ----------------

	/**
	 * Uma lanchonete pequena e completa: 1 função (Atendimento), 2 turnos,
	 * cobertura de 2 pessoas das 08:00 às 20:00 todo dia e [pessoas] funcionários de 42 h.
	 */
	protected fun montarOperacao(s: Sessao, pessoas: Int = 7): Operacao {
		val funcao = s.post("/api/funcoes", """{"nome":"Atendimento","cor":"#7c5cff"}""").esperar(201).numero("$.id")
		s.post("/api/turnos", """{"nome":"Manhã","inicio":"07:00","fim":"16:24","intervaloInicio":"11:00","intervaloMin":60}""").esperar(201)
		s.post("/api/turnos", """{"nome":"Tarde","inicio":"11:36","fim":"21:00","intervaloInicio":"16:00","intervaloMin":60}""").esperar(201)
		val dias = listOf("SEG", "TER", "QUA", "QUI", "SEX", "SAB", "DOM", "FERIADO")
		val itens = dias.joinToString(",") { """{"funcaoId":$funcao,"dia":"$it","inicio":"08:00","fim":"20:00","quantidade":2}""" }
		s.put("/api/cobertura", """{"itens":[$itens]}""").esperar(200)
		// 8h24 por dia em 5 dias = 42 h: pede acordo de compensação.
		s.put(
			"/api/empresa",
			"""{"nome":"Lanchonete Teste","cidade":"Campinas","uf":"SP","comercio":true,"acordoCompensacao":true,"convencaoPermiteFeriado":true,"abreEmFeriados":true,"empresaCidada":false}""",
		).esperar(200)
		val ids = (1..pessoas).map { i ->
			s.post(
				"/api/funcionarios",
				"""{"nome":"Pessoa $i","funcoes":[$funcao],"cargaSemanalMin":2520,"salarioCentavos":${200_000 + i * 1000}}""",
			).esperar(201).numero("$.id")
		}
		return Operacao(funcao, ids)
	}

	data class Operacao(val funcao: Long, val pessoas: List<Long>)

	companion object {
		const val SENHA = "senha-de-teste-123"
		private val CONTADOR = AtomicInteger()
	}
}
