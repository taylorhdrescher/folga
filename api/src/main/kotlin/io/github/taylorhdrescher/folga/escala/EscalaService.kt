package io.github.taylorhdrescher.folga.escala

import io.github.taylorhdrescher.folga.comum.FolgaProperties
import io.github.taylorhdrescher.folga.comum.NaoEncontradoException
import io.github.taylorhdrescher.folga.comum.RegraNegocioException
import io.github.taylorhdrescher.folga.comum.regra
import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.github.taylorhdrescher.folga.empresa.regimeSaida
import io.github.taylorhdrescher.folga.equipe.EquipeRepositorio
import io.github.taylorhdrescher.folga.operacao.ModeloSaida
import io.github.taylorhdrescher.folga.operacao.OperacaoRepositorio
import io.github.taylorhdrescher.folga.regras.Alocacao
import io.github.taylorhdrescher.folga.regras.Avaliacao
import io.github.taylorhdrescher.folga.regras.CalculoHoras
import io.github.taylorhdrescher.folga.regras.Contexto
import io.github.taylorhdrescher.folga.regras.Contratacao
import io.github.taylorhdrescher.folga.regras.Custos
import io.github.taylorhdrescher.folga.regras.Diagnostico
import io.github.taylorhdrescher.folga.regras.Gerador
import io.github.taylorhdrescher.folga.regras.Periodo
import io.github.taylorhdrescher.folga.regras.Simulador
import io.github.taylorhdrescher.folga.regras.Validador
import io.github.taylorhdrescher.folga.regras.Violacao
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * O ciclo de vida da escala:
 *
 *   gerar → RASCUNHO ⇄ (editar, regerar) → publicar → PUBLICADA
 *                                                    ↓ nova versão / troca aprovada
 *                                    RASCUNHO v2 → publicar → PUBLICADA v2 (v1 vira SUBSTITUIDA)
 *
 * Publicada não muda nunca (é a prova do que foi combinado com a equipe).
 * Períodos vivos de escalas diferentes não podem se sobrepor.
 */
@Service
class EscalaService(
	private val escalas: EscalaRepositorio,
	private val contextos: ContextoService,
	private val operacao: OperacaoRepositorio,
	private val equipe: EquipeRepositorio,
	private val relogio: Clock,
	props: FolgaProperties,
) {
	private val validador = Validador()
	private val gerador = Gerador(validador, Gerador.Config(iteracoes = props.gerador.iteracoes, tempoMaximoMs = props.gerador.tempoMaximoMs))

	fun listar(eu: UsuarioLogado): List<EscalaResumo> = escalas.listar(eu.empresaId).map(EscalaResumo::de)

	@Transactional
	fun gerar(eu: UsuarioLogado, d: GerarEntrada): EscalaDetalhe {
		val periodo = regra { Periodo(d.inicio, d.semanas) }
		val hoje = LocalDate.now(relogio)
		if (periodo.fim.isBefore(hoje)) throw RegraNegocioException("Esse período já passou.")
		if (d.inicio.isAfter(hoje.plusMonths(6))) throw RegraNegocioException("Gere escalas para até 6 meses à frente.")
		val mesmaData = escalas.versoes(eu.empresaId, d.inicio).filter { it.status != StatusEscala.SUBSTITUIDA }
		if (mesmaData.isNotEmpty()) {
			throw RegraNegocioException("Já existe uma escala começando em ${d.inicio.dayOfMonth}/${d.inicio.monthValue}. Abra ela ou crie uma nova versão.")
		}
		conferirSobreposicao(eu.empresaId, periodo, ignorarInicio = null)

		val ctx = contextos.montar(eu.empresaId, periodo)
		val modelos = contextos.modelos(eu.empresaId)
		if (ctx.funcionarios.isEmpty()) throw RegraNegocioException("Cadastre a equipe antes de gerar a escala.")
		if (modelos.isEmpty()) throw RegraNegocioException("Cadastre pelo menos um modelo de turno antes de gerar a escala.")
		if (ctx.demandas.isEmpty()) throw RegraNegocioException("Defina a cobertura mínima (quantas pessoas em cada horário) antes de gerar.")

		val resultado = gerador.gerar(ctx, modelos)
		val id = escalas.criar(
			eu.empresaId, d.inicio, d.semanas, escalas.proximaVersao(eu.empresaId, d.inicio), StatusEscala.RASCUNHO,
			origem = null, motivo = "Gerada automaticamente", nota = resultado.nota.pontos, agora = relogio.instant(), por = eu.nome,
		)
		escalas.substituirAlocacoes(id, resultado.alocacoes)
		return detalhe(eu, id)
	}

	@Transactional
	fun regerar(eu: UsuarioLogado, id: Long): EscalaDetalhe {
		val escala = rascunho(eu, id)
		val ctx = contextos.montar(eu.empresaId, escala.periodo)
		val resultado = gerador.gerar(ctx, contextos.modelos(eu.empresaId))
		escalas.substituirAlocacoes(id, resultado.alocacoes)
		escalas.definirNota(id, resultado.nota.pontos)
		return detalhe(eu, id)
	}

	fun detalhe(eu: UsuarioLogado, id: Long): EscalaDetalhe {
		val escala = escalas.buscar(eu.empresaId, id)
		val ctx = contextos.montar(eu.empresaId, escala.periodo)
		val alocacoes = escalas.alocacoes(id)
		val validacao = validador.validar(alocacoes, ctx)
		val nota = Avaliacao.nota(alocacoes, ctx, validacao)
		val modelos = operacao.modelos(eu.empresaId)
		val funcoes = operacao.funcoes(eu.empresaId)
		val todos = equipe.listar(eu.empresaId)
		val porPessoa = alocacoes.groupBy { it.funcionarioId }
		val regime = ctx.regimeDoPeriodo()

		// Quem está na equipe hoje ou aparece na escala (mesmo se foi desligado depois).
		val pessoas = todos.filter { it.id in ctx.funcionarios || it.id in porPessoa }.map { c ->
			val f = ctx.funcionarios[c.id] ?: c.paraRegras(emptyList())
			val turnos = porPessoa[c.id].orEmpty()
			val semanas = CalculoHoras.semanas(f, turnos, ctx)
			PessoaNaEscala(
				id = c.id, nome = c.nome, funcoes = c.funcoes, cargaSemanalMin = c.cargaSemanalMin,
				cargaEfetivaMin = f.cargaEfetivaMin(regime), menorDeIdade = c.menorDeIdade, aprendiz = c.aprendiz,
				folgasPreferidas = c.folgasPreferidas.map { it.value }.sorted(),
				ausencias = f.ausencias.filter { !it.fim.isBefore(escala.inicio) && !it.inicio.isAfter(escala.fim) }
					.map { AusenciaCurta(it.tipo.rotulo, it.inicio, it.fim) },
				minutosPorSemana = semanas.map { it.trabalhadoMin },
				extrasMin = semanas.sumOf { it.extraMin },
				domingos = nota.domingosPorPessoa[c.id] ?: turnos.count { it.data.dayOfWeek == DayOfWeek.SUNDAY },
			)
		}
		val diagnosticos = Diagnostico.explicar(validacao.mapa.buracos(), alocacoes, ctx, contextos.modelos(eu.empresaId), validador)
		return EscalaDetalhe(
			escala = EscalaResumo.de(escala),
			regime = regimeSaida(regime),
			funcoes = funcoes,
			modelos = modelos.map(ModeloSaida::de),
			pessoas = pessoas,
			dias = ctx.periodo.dias.map { DiaSaida(it, ctx.feriados[it], ctx.ehFeriado(it) && !ctx.politica.abreEmFeriados) },
			turnos = alocacoes.map(TurnoSaida::de),
			violacoes = ordenar(validacao.violacoes).map(ViolacaoSaida::de),
			cobertura = validacao.mapa.funcoes.sorted().flatMap { funcao ->
				ctx.periodo.dias.map { data -> CoberturaDia(funcao, data, validacao.mapa.porHora(funcao, data).map { listOf(it.first, it.second) }) }
			},
			diagnosticos = diagnosticos.map {
				DiagnosticoSaida(it.buraco.data, it.buraco.funcaoId, hora(it.buraco.inicioMin), hora(it.buraco.fimMin), it.buraco.faltam, it.resumo)
			},
			nota = NotaSaida(nota.pontos, nota.coberturaPercentual, nota.justicaDomingos, nota.preferenciasAtendidas, nota.preferenciasTotal, nota.horasExtrasMin),
			podePublicar = escala.status == StatusEscala.RASCUNHO && validacao.podePublicar,
			editavel = escala.status == StatusEscala.RASCUNHO,
			versoes = escalas.versoes(eu.empresaId, escala.inicio).map(EscalaResumo::de),
		)
	}

	/**
	 * Aplica mudanças no rascunho. Com `simular`, só confere e devolve o que
	 * mudaria (o site usa isso enquanto a pessoa arrasta um turno).
	 */
	@Transactional
	fun alterar(eu: UsuarioLogado, id: Long, d: AlteracaoEntrada): Any {
		val escala = rascunho(eu, id)
		val ctx = contextos.montar(eu.empresaId, escala.periodo)
		val antes = escalas.alocacoes(id)
		val depois = aplicar(antes, d.mudancas, ctx)
		if (!d.simular) {
			escalas.substituirAlocacoes(id, depois)
			escalas.definirNota(id, Avaliacao.nota(depois, ctx, validador.validar(depois, ctx)).pontos)
			return detalhe(eu, id)
		}
		val vAntes = validador.validar(antes, ctx)
		val vDepois = validador.validar(depois, ctx)
		val chavesAntes = vAntes.violacoes.map { it.chave() }.toSet()
		val chavesDepois = vDepois.violacoes.map { it.chave() }.toSet()
		return AlteracaoSimulada(
			novas = ordenar(vDepois.violacoes.filter { it.chave() !in chavesAntes }).map(ViolacaoSaida::de),
			resolvidas = chavesAntes.count { it !in chavesDepois },
			bloqueiosDepois = vDepois.bloqueios.size,
			coberturaAntes = Avaliacao.nota(antes, ctx, vAntes).coberturaPercentual,
			coberturaDepois = Avaliacao.nota(depois, ctx, vDepois).coberturaPercentual,
		)
	}

	@Transactional
	fun publicar(eu: UsuarioLogado, id: Long): EscalaDetalhe {
		val escala = rascunho(eu, id)
		conferirSobreposicao(eu.empresaId, escala.periodo, ignorarInicio = escala.inicio)
		val ctx = contextos.montar(eu.empresaId, escala.periodo)
		val alocacoes = escalas.alocacoes(id)
		val validacao = validador.validar(alocacoes, ctx)
		if (!validacao.podePublicar) {
			val n = validacao.bloqueios.size
			throw RegraNegocioException("A escala tem $n problema(s) que a lei não permite. Corrija os itens em vermelho antes de publicar.")
		}
		escalas.substituirPublicadas(eu.empresaId, escala.inicio, exceto = id)
		escalas.publicar(eu.empresaId, id, relogio.instant(), eu.nome, Avaliacao.nota(alocacoes, ctx, validacao).pontos)
		return detalhe(eu, id)
	}

	/** Copia a publicada para um rascunho novo (para mudar algo depois de publicar). */
	@Transactional
	fun novaVersao(eu: UsuarioLogado, id: Long): EscalaDetalhe {
		val escala = escalas.buscar(eu.empresaId, id)
		if (escala.status != StatusEscala.PUBLICADA) throw RegraNegocioException("Só dá para criar versão nova a partir da escala publicada.")
		if (escalas.versoes(eu.empresaId, escala.inicio).any { it.status == StatusEscala.RASCUNHO }) {
			throw RegraNegocioException("Já existe um rascunho dessa escala. Continue nele.")
		}
		val nova = escalas.criar(
			eu.empresaId, escala.inicio, escala.semanas, escalas.proximaVersao(eu.empresaId, escala.inicio), StatusEscala.RASCUNHO,
			origem = escala.id, motivo = "Ajuste da versão ${escala.versao}", nota = escala.nota, agora = relogio.instant(), por = eu.nome,
		)
		escalas.substituirAlocacoes(nova, escalas.alocacoes(escala.id))
		return detalhe(eu, nova)
	}

	/**
	 * Publica direto uma versão nova com outros turnos (usado quando o
	 * gerente aprova uma troca entre colegas). Confere as regras de novo.
	 */
	@Transactional
	fun publicarVersaoCom(empresaId: Long, base: EscalaLinha, alocacoes: List<Alocacao>, motivo: String, por: String): Long {
		val ctx = contextos.montar(empresaId, base.periodo)
		val validacao = validador.validar(alocacoes, ctx)
		if (!validacao.podePublicar) throw RegraNegocioException("Com essa mudança a escala quebraria uma regra: ${validacao.bloqueios.first().mensagem}")
		val id = escalas.criar(
			empresaId, base.inicio, base.semanas, escalas.proximaVersao(empresaId, base.inicio), StatusEscala.PUBLICADA,
			origem = base.id, motivo = motivo, nota = Avaliacao.nota(alocacoes, ctx, validacao).pontos, agora = relogio.instant(), por = por,
		)
		escalas.substituirAlocacoes(id, alocacoes)
		escalas.substituirPublicadas(empresaId, base.inicio, exceto = id)
		return id
	}

	@Transactional
	fun apagar(eu: UsuarioLogado, id: Long) {
		rascunho(eu, id)
		escalas.apagar(eu.empresaId, id)
	}

	fun custos(eu: UsuarioLogado, id: Long): CustosSaida {
		val escala = escalas.buscar(eu.empresaId, id)
		val ctx = contextos.montar(eu.empresaId, escala.periodo)
		val r = Custos.calcular(escalas.alocacoes(id), ctx)
		val nomes = ctx.funcionarios.mapValues { it.value.nome }
		return CustosSaida(
			pessoas = r.pessoas.map {
				CustoPessoaSaida(
					it.funcionarioId, nomes[it.funcionarioId] ?: "—", it.salarioCentavos, it.divisor, it.valorHoraCentavos,
					it.extraMin, it.extraCentavos, it.noturnoMin, it.noturnoCentavos, it.feriadoMin, it.feriadoCentavos,
				)
			},
			folhaMensalCentavos = r.folhaMensalCentavos,
			adicionaisMensaisCentavos = r.adicionaisMensaisCentavos,
			totalMensalCentavos = r.totalMensalCentavos,
			custoPorHoraCentavos = r.custoPorHoraCentavos,
			aviso = AVISO_CUSTOS,
		)
	}

	fun sugestoes(eu: UsuarioLogado, id: Long): List<SugestaoSaida> {
		val escala = escalas.buscar(eu.empresaId, id)
		val ctx = contextos.montar(eu.empresaId, escala.periodo)
		val nomes = operacao.funcoes(eu.empresaId).associate { it.id to it.nome }
		return Contratacao.sugerir(ctx, contextos.modelos(eu.empresaId), escalas.alocacoes(id), gerador).map { sugestaoSaida(it, nomes, eu.ehDono) }
	}

	/** A mesma equipe nos regimes de 44 h, 42 h e 40 h (dono: envolve salários). */
	fun simular(eu: UsuarioLogado, d: SimulacaoEntrada): SimulacaoSaida {
		val hoje = LocalDate.now(relogio)
		val inicio = d.inicio ?: hoje.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
		val periodo = regra { Periodo(inicio, 4) }
		val ctx = contextos.montar(eu.empresaId, periodo)
		val modelos = contextos.modelos(eu.empresaId)
		if (ctx.funcionarios.isEmpty() || modelos.isEmpty() || ctx.demandas.isEmpty()) {
			throw RegraNegocioException("Cadastre equipe, turnos e cobertura antes de simular.")
		}
		val nomes = operacao.funcoes(eu.empresaId).associate { it.id to it.nome }
		val cenarios = Simulador.comparar(ctx, modelos, gerador).map { c ->
			val contratacao = c.sugestoes.sumOf { it.salarioEstimadoCentavos }
			val comSalario = c.custos.pessoas.filter { it.salarioCentavos > 0 }
			val valorHora = if (comSalario.isEmpty()) 0L else comSalario.sumOf { it.valorHoraCentavos } / comSalario.size
			CenarioSaida(
				regime = regimeSaida(c.regime),
				capacidadeSemanalMin = c.capacidadeSemanalMin,
				necessidadeSemanalMin = c.necessidadeSemanalMin,
				coberturaPercentual = c.resultado.nota.coberturaPercentual,
				buracoSemanalMin = c.resultado.validacao.mapa.deficitTotal() * 15 / periodo.semanas,
				horasExtrasMin = c.resultado.nota.horasExtrasMin,
				folhaMensalCentavos = c.custos.folhaMensalCentavos,
				adicionaisMensaisCentavos = c.custos.adicionaisMensaisCentavos,
				contratacaoMensalCentavos = contratacao,
				totalMensalCentavos = c.custos.totalMensalCentavos + contratacao,
				valorHoraMedioCentavos = valorHora,
				sugestoes = c.sugestoes.map { sugestaoSaida(it, nomes, true) },
				bloqueios = c.resultado.validacao.bloqueios.size,
			)
		}
		return SimulacaoSaida(inicio, periodo.semanas, cenarios, AVISO_CUSTOS)
	}

	// ------------------------------------------------------------------

	private fun rascunho(eu: UsuarioLogado, id: Long): EscalaLinha {
		val escala = escalas.buscar(eu.empresaId, id)
		if (escala.status != StatusEscala.RASCUNHO) throw RegraNegocioException("Escala publicada não muda. Crie uma nova versão para ajustar.")
		return escala
	}

	private fun conferirSobreposicao(empresa: Long, periodo: Periodo, ignorarInicio: LocalDate?) {
		val conflito = escalas.vivas(empresa).firstOrNull {
			it.inicio != ignorarInicio && !it.fim.isBefore(periodo.inicio) && !it.inicio.isAfter(periodo.fim)
		}
		if (conflito != null) {
			throw RegraNegocioException(
				"O período encosta na escala de ${conflito.inicio.dayOfMonth}/${conflito.inicio.monthValue} a ${conflito.fim.dayOfMonth}/${conflito.fim.monthValue}. Escolha outra data.",
			)
		}
	}

	/** Aplica pôr/tirar turno; confere que a pessoa é da empresa e a data está no período. */
	private fun aplicar(atuais: List<Alocacao>, mudancas: List<MudancaEntrada>, ctx: Contexto): List<Alocacao> {
		val mapa = atuais.associateBy { it.funcionarioId to it.data }.toMutableMap()
		for (m in mudancas) {
			if (!ctx.periodo.contem(m.data)) throw RegraNegocioException("A data ${m.data} está fora da escala.")
			// Pessoa de outra empresa (ou desligada) = não encontrada.
			if (m.funcionarioId !in ctx.funcionarios) throw NaoEncontradoException("Funcionário não encontrado.")
			val chave = m.funcionarioId to m.data
			val t = m.turno
			if (t == null) {
				mapa.remove(chave)
			} else {
				mapa[chave] = Alocacao(m.funcionarioId, m.data, t.funcaoId, t.turno())
			}
		}
		return mapa.values.sortedWith(compareBy({ it.data }, { it.funcionarioId }))
	}

	private fun ordenar(v: List<Violacao>) = v.sortedWith(compareBy({ it.gravidade }, { it.data }, { it.funcionarioId }))

	private fun Violacao.chave() = listOf(regra, funcionarioId, data, funcaoId, mensagem)

	private fun hora(minutos: Int) = "%02d:%02d".format(minutos / 60 % 24, minutos % 60)

	private fun sugestaoSaida(s: Contratacao.Sugestao, nomes: Map<Long, String>, mostrarSalario: Boolean) = SugestaoSaida(
		s.funcaoId, nomes[s.funcaoId] ?: "—", s.cargaSemanalMin, s.buracoMin, s.cobertoMin, s.percentual,
		if (mostrarSalario) s.salarioEstimadoCentavos else 0, s.turnos.map(TurnoSaida::de),
	)

	companion object {
		const val AVISO_CUSTOS = "Estimativa para decidir, não é a folha de pagamento: sem encargos (INSS, FGTS) nem regras da sua convenção coletiva."
	}
}
