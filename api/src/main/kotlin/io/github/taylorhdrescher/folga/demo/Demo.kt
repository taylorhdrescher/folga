package io.github.taylorhdrescher.folga.demo

import io.github.taylorhdrescher.folga.comum.FolgaProperties
import io.github.taylorhdrescher.folga.comum.Tokens
import io.github.taylorhdrescher.folga.empresa.EmpresaRepositorio
import io.github.taylorhdrescher.folga.empresa.EmpresaService
import io.github.taylorhdrescher.folga.empresa.EuSaida
import io.github.taylorhdrescher.folga.empresa.Papel
import io.github.taylorhdrescher.folga.empresa.Sessoes
import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.github.taylorhdrescher.folga.empresa.UsuarioRepositorio
import io.github.taylorhdrescher.folga.equipe.EquipeRepositorio
import io.github.taylorhdrescher.folga.equipe.FuncionarioCadastro
import io.github.taylorhdrescher.folga.escala.EscalaService
import io.github.taylorhdrescher.folga.escala.GerarEntrada
import io.github.taylorhdrescher.folga.operacao.OperacaoRepositorio
import io.github.taylorhdrescher.folga.regras.Ausencia
import io.github.taylorhdrescher.folga.regras.Demanda
import io.github.taylorhdrescher.folga.regras.DiaCobertura
import io.github.taylorhdrescher.folga.regras.DiaCobertura.DOM
import io.github.taylorhdrescher.folga.regras.DiaCobertura.FERIADO
import io.github.taylorhdrescher.folga.regras.DiaCobertura.SAB
import io.github.taylorhdrescher.folga.regras.LicencaPaternidade
import io.github.taylorhdrescher.folga.regras.TipoAusencia
import io.github.taylorhdrescher.folga.regras.Turno
import io.github.taylorhdrescher.folga.trocas.PropostaEntrada
import io.github.taylorhdrescher.folga.trocas.TrocaService
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.LoggerFactory
import org.springframework.http.HttpStatus
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.crypto.password.PasswordEncoder
import org.springframework.stereotype.Component
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.time.Clock
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime

/*
 * Demonstração: cada visitante ganha a SUA padaria de mentira, com 14
 * funcionários fictícios, escala já publicada e uma troca esperando
 * resposta. Some sozinha depois de 48 h. Nenhum dado é de pessoa real.
 */

data class DemoEntrada(val papel: Papel = Papel.DONO)

data class DemoSaida(val eu: EuSaida, val linkFuncionario: String, val funcionario: String)

@Service
class DemoService(
	private val empresas: EmpresaRepositorio,
	private val usuarios: UsuarioRepositorio,
	private val empresaService: EmpresaService,
	private val operacao: OperacaoRepositorio,
	private val equipe: EquipeRepositorio,
	private val escalas: EscalaService,
	private val trocas: TrocaService,
	private val senhas: PasswordEncoder,
	private val props: FolgaProperties,
	private val relogio: Clock,
) {
	private fun h(texto: String) = LocalTime.parse(texto)

	@Transactional
	fun criar(papel: Papel): Pair<io.github.taylorhdrescher.folga.empresa.Usuario, DemoSaida> {
		val agora = relogio.instant()
		val hoje = LocalDate.now(relogio)
		val segunda = hoje.with(DayOfWeek.MONDAY)
		val empresa = empresas.criar("Padaria Trigo Bom", "Campinas", "SP", comercio = true, demo = true, expiraEm = agora.plus(Duration.ofHours(props.demoHoras)), agora = agora)
		// Escala de 8h24 por dia (42 h em 5 dias) pede acordo de compensação (CLT, art. 59, § 2º).
		empresas.atualizar(empresas.buscar(empresa).copy(acordoCompensacao = true))

		// Ninguém entra na demo por senha: a sessão é aberta direto. A senha é aleatória e descartada.
		val sufixo = Tokens.novo().take(12).lowercase()
		fun usuario(nome: String, p: Papel) =
			usuarios.criar(empresa, nome, "demo-$sufixo-${p.name.lowercase()}@exemplo.invalid", senhas.encode(Tokens.novo())!!, p, agora)
		val dono = usuario("Rita Andrade", Papel.DONO)
		val gerente = usuario("Paulo Mendes", Papel.GERENTE)

		val balcao = operacao.criarFuncao(empresa, "Balcão", "#f59e0b")
		val caixa = operacao.criarFuncao(empresa, "Caixa", "#22c55e")
		val producao = operacao.criarFuncao(empresa, "Produção", "#7c5cff")

		listOf(
			"Forno" to Turno(h("05:00"), h("14:24"), h("09:00"), 60),
			"Abertura" to Turno(h("06:00"), h("15:24"), h("10:00"), 60),
			"Meio" to Turno(h("09:00"), h("18:24"), h("13:00"), 60),
			"Fechamento" to Turno(h("11:36"), h("21:00"), h("15:00"), 60),
			"Tarde" to Turno(h("12:00"), h("21:24"), h("17:00"), 60),
			"Curto manhã" to Turno(h("07:00"), h("13:15"), h("10:00"), 15),
			"Curto tarde" to Turno(h("14:45"), h("21:00"), h("18:00"), 15),
			"Forno curto" to Turno(h("05:00"), h("11:15"), h("08:00"), 15),
		).forEach { (nome, turno) -> operacao.salvarModelo(empresa, null, nome, turno) }

		val util = DiaCobertura.entries.filter { it != SAB && it != DOM && it != FERIADO }
		val demandas = buildList {
			for (dia in util + SAB) {
				add(Demanda(producao, dia, h("05:00"), h("09:00"), 2))
				add(Demanda(producao, dia, h("09:00"), h("13:00"), 1))
				add(Demanda(balcao, dia, h("06:00"), h("10:00"), 2))
				add(Demanda(balcao, dia, h("10:00"), h("17:00"), 2))
				add(Demanda(balcao, dia, h("17:00"), h("21:00"), 2))
				// Almoço e lanche da tarde: dois caixas abertos.
				add(Demanda(caixa, dia, h("06:00"), h("11:00"), 1))
				add(Demanda(caixa, dia, h("11:00"), h("15:00"), 2))
				add(Demanda(caixa, dia, h("15:00"), h("21:00"), 1))
			}
			// Sábado de manhã é o pico: mais gente no balcão.
			add(Demanda(balcao, SAB, h("07:00"), h("10:00"), 1))
			for (dia in listOf(DOM, FERIADO)) {
				add(Demanda(producao, dia, h("05:00"), h("11:00"), 1))
				add(Demanda(balcao, dia, h("07:00"), h("13:00"), 2))
				add(Demanda(caixa, dia, h("07:00"), h("13:00"), 1))
			}
		}
		operacao.substituirCobertura(empresa, demandas)

		// Nomes e salários inventados. Dois contratos ainda em 44 h (para o painel avisar).
		data class P(val nome: String, val funcoes: Set<Long>, val carga: Int, val salario: Long, val folgas: Set<Int> = emptySet(), val menor: Boolean = false, val aprendiz: Boolean = false)
		val h42 = 42 * 60
		val pessoas = listOf(
			P("Ana Ribeiro", setOf(balcao, caixa), h42, 2_250_00, setOf(7)),
			P("Bruno Tavares", setOf(producao), h42, 2_900_00),
			P("Carla Nunes", setOf(balcao), h42, 2_150_00, setOf(6)),
			P("Diego Moura", setOf(producao, balcao), h42, 2_800_00),
			P("Elisa Prado", setOf(caixa), h42, 2_100_00, setOf(7)),
			P("Fábio Lins", setOf(producao), 44 * 60, 3_100_00),
			P("Gabriela Rocha", setOf(balcao, caixa), h42, 2_200_00),
			P("Hugo Matos", setOf(balcao), h42, 2_150_00, setOf(1)),
			P("Iara Campos", setOf(caixa, balcao), h42, 2_150_00),
			P("João Vitor Alves", setOf(balcao), 30 * 60, 1_150_00, setOf(6, 7), menor = true, aprendiz = true),
			P("Karina Duarte", setOf(caixa), h42, 2_100_00, setOf(3)),
			P("Lucas Fontes", setOf(balcao), h42, 2_150_00),
			P("Marta Siqueira", setOf(balcao, caixa), 44 * 60, 2_400_00, setOf(7)),
			P("Otávio Reis", setOf(producao, balcao), h42, 2_700_00, setOf(5)),
		)
		val ids = pessoas.associate { p ->
			p.nome to equipe.salvar(
				empresa, null,
				FuncionarioCadastro(0, p.nome, p.carga, p.salario, p.menor, p.aprendiz, p.folgas.map(DayOfWeek::of).toSet(), true, p.funcoes, false),
				agora,
			)
		}
		equipe.criarAusencia(empresa, ids.getValue("Carla Nunes"), Ausencia(TipoAusencia.FERIAS, segunda.plusDays(14), segunda.plusDays(27)), "Férias combinadas em novembro", agora)
		equipe.criarAusencia(empresa, ids.getValue("Diego Moura"), LicencaPaternidade.ausencia(segunda.plusDays(14), empresaCidada = false), "Nascimento previsto", agora)
		equipe.criarAusencia(empresa, ids.getValue("Lucas Fontes"), Ausencia(TipoAusencia.ATESTADO, segunda.plusDays(2), segunda.plusDays(3)), null, agora)

		// Escala de 4 semanas a partir desta segunda, já publicada.
		val logadoDono = UsuarioLogado(usuarios.buscar(empresa, dono))
		val escala = escalas.gerar(logadoDono, GerarEntrada(segunda, 4))
		escalas.publicar(logadoDono, escala.escala.id)

		// Duas trocas de exemplo: uma esperando a gerência e uma esperando o colega
		// (essa aparece no link do funcionário, para aceitar).
		val turnos = escalas.detalhe(logadoDono, escala.escala.id).turnos
		val funcoesDe = pessoas.associate { ids.getValue(it.nome) to it.funcoes }
		val usados = mutableSetOf<Long>()
		val turnoDe = turnos.associateBy { it.funcionarioId to it.data }
		fun semana(d: java.time.LocalDate) = java.time.temporal.ChronoUnit.DAYS.between(segunda, d) / 7
		// Com 2 folgas por semana, "cobrir" um dia só cabe para quem tem folga
		// sobrando (meio período). Por isso também tenta a troca de verdade, em
		// 2 dias da mesma semana: eu trabalho no 1º e você no 2º, e cada um fica
		// com as mesmas folgas. Assim a demo não depende da escala exata gerada.
		fun tentarTroca(mensagem: String): Pair<Long, Long>? {
			val dias = (2..20L).map { hoje.plusDays(it) }
			for (data in dias) {
				for (t in turnos.filter { it.data == data }) {
					val eu = t.funcionarioId
					if (eu in usados) continue
					val livres = ids.values.filter { id ->
						id != eu && id !in usados && (id to data) !in turnoDe && funcoesDe.getValue(id).contains(t.funcaoId)
					}
					for (colega in livres) {
						val volta = dias.filter { d ->
							d != data && semana(d) == semana(data) && (eu to d) !in turnoDe &&
								turnoDe[colega to d]?.let { funcoesDe.getValue(eu).contains(it.funcaoId) } == true
						}
						val opcoes = listOf(listOf(data)) + volta.map { listOf(data, it) }
						for (datas in opcoes) {
							val proposta = PropostaEntrada(colega, datas, mensagem)
							if (runCatching { trocas.simular(empresa, eu, proposta).possivel }.getOrDefault(false)) {
								val troca = trocas.propor(empresa, eu, proposta)
								usados += eu
								usados += colega
								return troca.id to colega
							}
						}
					}
				}
			}
			return null
		}
		tentarTroca("Consegue cobrir pra mim? Tenho consulta médica.")?.let { (id, colega) -> trocas.responder(empresa, colega, id, aceitar = true) }
		val paraOColega = tentarTroca("Troca comigo? É o aniversário da minha filha.")

		// O link de exemplo é de quem tem uma troca para responder (ou da Ana).
		val pessoaDoLink = paraOColega?.second ?: ids.getValue("Ana Ribeiro")
		val token = Tokens.novo()
		equipe.definirToken(empresa, pessoaDoLink, Tokens.hash(token), agora)

		val entrar = usuarios.buscar(empresa, if (papel == Papel.DONO) dono else gerente)
		val nome = pessoas.first { ids.getValue(it.nome) == pessoaDoLink }.nome
		return entrar to DemoSaida(empresaService.eu(entrar), "/f/$token", nome)
	}

	fun limpar(): Int = empresas.apagarDemosVencidas(relogio.instant())
}

@RestController
@Tag(name = "Demonstração")
class DemoController(private val servico: DemoService, private val sessoes: Sessoes) {

	@PostMapping("/api/demo")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Cria uma padaria fictícia só sua (some em 48 h) e já entra nela")
	fun criar(@RequestBody(required = false) d: DemoEntrada?, req: HttpServletRequest, res: HttpServletResponse): DemoSaida {
		val (usuario, saida) = servico.criar(d?.papel ?: Papel.DONO)
		sessoes.entrar(usuario, req, res)
		return saida
	}
}

@Component
class LimpezaDemo(private val servico: DemoService) {
	private val log = LoggerFactory.getLogger(javaClass)

	@Scheduled(fixedDelayString = "PT30M", initialDelayString = "PT1M")
	fun limpar() {
		val n = servico.limpar()
		if (n > 0) log.info("Demonstrações vencidas apagadas: {}", n)
	}
}
