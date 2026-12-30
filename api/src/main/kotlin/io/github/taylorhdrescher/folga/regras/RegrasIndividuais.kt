package io.github.taylorhdrescher.folga.regras

import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate

/**
 * Uma regra que olha a escala de UMA pessoa.
 *
 * Recebe os turnos dela em ordem (incluindo os dias de histórico antes do
 * período) e escreve as violações em [saida]. Só reporta o que acontece
 * dentro do período: o passado serve de contexto, não de acusação.
 */
fun interface RegraIndividual {
	fun avaliar(funcionario: Funcionario, turnos: List<Alocacao>, ctx: Contexto, saida: MutableList<Violacao>)
}

object RegrasIndividuais {

	private const val ONZE_HORAS = 11 * 60L
	private const val UM_DIA = 24 * 60L

	/** Exerce a função do turno? */
	val funcao = RegraIndividual { f, turnos, ctx, saida ->
		turnos.noPeriodo(ctx).filter { it.funcaoId !in f.funcoes }.forEach {
			saida += Violacao(CodigoRegra.FUNCAO, "${f.nome} não está cadastrada nessa função (${it.data.curta()}).", f.id, it.data)
		}
	}

	/** Férias, licença ou atestado. */
	val ausencia = RegraIndividual { f, turnos, ctx, saida ->
		turnos.noPeriodo(ctx).forEach { t ->
			f.ausenteEm(t.data)?.let {
				saida += Violacao(CodigoRegra.AUSENCIA, "${f.nome} está de ${it.tipo.rotulo.lowercase()} em ${t.data.curta()}.", f.id, t.data)
			}
		}
	}

	val turnoDuplo = RegraIndividual { f, turnos, ctx, saida ->
		turnos.noPeriodo(ctx).groupBy { it.data }.filterValues { it.size > 1 }.keys.forEach {
			saida += Violacao(CodigoRegra.TURNO_DUPLO, "${f.nome} tem mais de um turno em ${it.curta()}.", f.id, it)
		}
	}

	/**
	 * CLT, art. 71: trabalho de mais de 6 h exige intervalo de 1 h a 2 h;
	 * de mais de 4 h até 6 h, intervalo de 15 min.
	 */
	val intervalo = RegraIndividual { f, turnos, ctx, saida ->
		turnos.noPeriodo(ctx).forEach { t ->
			val trabalho = t.turno.trabalhadoMin
			val pausa = t.turno.intervaloMin
			val problema = when {
				trabalho > 360 && pausa < 60 -> "turno de ${formatarDuracao(trabalho)} pede pelo menos 1 h de intervalo"
				trabalho > 360 && pausa > 120 -> "intervalo acima de 2 h só com acordo escrito"
				trabalho > 240 && pausa < 15 -> "turno de ${formatarDuracao(trabalho)} pede 15 min de intervalo"
				else -> null
			}
			if (problema != null) {
				saida += Violacao(CodigoRegra.INTERVALO, "${t.data.curta()}: $problema.", f.id, t.data)
			}
		}
	}

	/** Até 10 h no dia (8 h + 2 h extras). Aprendiz, até 6 h. */
	val jornadaDiaria = RegraIndividual { f, turnos, ctx, saida ->
		turnos.noPeriodo(ctx).forEach { t ->
			val computado = CalculoHoras.computadoMin(t.turno)
			if (computado > 600) {
				saida += Violacao(CodigoRegra.JORNADA_DIARIA, "${t.data.curta()}: ${formatarDuracao(computado)} de trabalho; o máximo é 10 h.", f.id, t.data)
			}
			if (f.aprendiz && computado > 360) {
				saida += Violacao(CodigoRegra.APRENDIZ_JORNADA, "${t.data.curta()}: ${formatarDuracao(computado)} para aprendiz; o máximo é 6 h.", f.id, t.data)
			}
		}
	}

	val menorNoturno = RegraIndividual { f, turnos, ctx, saida ->
		if (!f.menorDeIdade) return@RegraIndividual
		turnos.noPeriodo(ctx).filter { CalculoHoras.noturnoRealMin(it.turno) > 0 }.forEach {
			saida += Violacao(CodigoRegra.MENOR_NOTURNO, "${it.data.curta()}: turno ${it.turno} entra no horário noturno.", f.id, it.data)
		}
	}

	/**
	 * Descanso entre turnos. Sem folga no meio: 11 h (CLT, art. 66).
	 * Com folga no meio: 24 h por folga + 11 h (art. 67 e Súmula 110 do TST).
	 * Fechar às 23h no sábado, folgar no domingo e abrir às 8h na segunda dá
	 * 33 h: faltam 2 h para as 35 h.
	 */
	val descanso = RegraIndividual { f, turnos, ctx, saida ->
		val ordem = turnos.distinctBy { it.data }
		for ((anterior, proximo) in ordem.zipWithNext()) {
			if (!ctx.periodo.contem(proximo.data)) continue
			val folgasNoMeio = Duration.between(anterior.data.atStartOfDay(), proximo.data.atStartOfDay()).toDays() - 1
			val descanso = Duration.between(anterior.fim, proximo.inicio).toMinutes()
			if (folgasNoMeio <= 0) {
				if (descanso < ONZE_HORAS) {
					saida += Violacao(
						CodigoRegra.INTERJORNADA,
						"Entre ${anterior.data.curta()} e ${proximo.data.curta()} o descanso é de ${formatarDuracao(descanso.toInt())}; o mínimo é 11 h.",
						f.id, proximo.data,
					)
				}
			} else {
				val exigido = minOf(folgasNoMeio, 2) * UM_DIA + ONZE_HORAS
				if (descanso < exigido) {
					saida += Violacao(
						CodigoRegra.DESCANSO_SEMANAL,
						"Entre ${anterior.data.curta()} e ${proximo.data.curta()} o descanso é de ${formatarDuracao(descanso.toInt())}; " +
							"com ${if (folgasNoMeio >= 2) "2 folgas" else "1 folga"} no meio, o mínimo é ${formatarDuracao(exigido.toInt())}.",
						f.id, proximo.data,
					)
				}
			}
		}
	}

	/** Folga dentro de cada 7 dias: no máximo 6 dias seguidos (OJ 410 do TST). */
	val diasSeguidos = RegraIndividual { f, turnos, ctx, saida ->
		var seguidos = 0
		var anterior: LocalDate? = null
		for (data in turnos.map { it.data }.distinct()) {
			seguidos = if (anterior != null && anterior.plusDays(1) == data) seguidos + 1 else 1
			anterior = data
			if (seguidos == 7 && ctx.periodo.contem(data)) {
				saida += Violacao(CodigoRegra.DIAS_SEGUIDOS, "${f.nome} chega a 7 dias seguidos em ${data.curta()}.", f.id, data)
			}
		}
	}

	/** Duas folgas por semana (uma no regime antigo de 44 h). */
	val folgasSemanais = RegraIndividual { f, turnos, ctx, saida ->
		val diasComTurno = turnos.map { it.data }.toSet()
		for (semana in 0 until ctx.periodo.semanas) {
			val inicio = ctx.periodo.inicioDaSemana(semana)
			val livres = (0L..6L).count { inicio.plusDays(it) !in diasComTurno }
			val exigidas = ctx.regimeDaSemana(semana).folgasSemanais
			if (livres < exigidas) {
				saida += Violacao(
					CodigoRegra.FOLGAS_SEMANAIS,
					"Semana de ${inicio.curta()}: ${f.nome} tem $livres folga(s); a regra pede $exigidas.",
					f.id, inicio,
				)
			}
		}
	}

	/**
	 * Comércio: o repouso cai num domingo pelo menos uma vez a cada 3 semanas.
	 * Fora do comércio: avisa se não houver nenhum domingo de folga no período.
	 */
	val domingos = RegraIndividual { f, turnos, ctx, saida ->
		val diasComTurno = turnos.map { it.data }.toSet()
		val domingos = ctx.periodo.dias.filter { it.dayOfWeek == DayOfWeek.SUNDAY }
		if (ctx.politica.comercio) {
			domingos.windowed(3).filter { janela -> janela.all { it in diasComTurno } }.forEach { janela ->
				saida += Violacao(
					CodigoRegra.DOMINGO_COMERCIO,
					"${f.nome} trabalha 3 domingos seguidos (${janela.first().curta()} a ${janela.last().curta()}).",
					f.id, janela.last(),
				)
			}
		} else if (domingos.size >= 4 && domingos.all { it in diasComTurno }) {
			saida += Violacao(CodigoRegra.DOMINGO_PREFERENCIAL, "${f.nome} não folga em nenhum domingo do período.", f.id, null)
		}
	}

	/** Hora extra (alerta) e menor de idade com hora extra (proibido). */
	val horaExtra = RegraIndividual { f, turnos, ctx, saida ->
		CalculoHoras.semanas(f, turnos, ctx).filter { it.extraMin > 0 }.forEach { s ->
			val inicio = ctx.periodo.inicioDaSemana(s.semana)
			val codigo = if (f.menorDeIdade) CodigoRegra.MENOR_HORA_EXTRA else CodigoRegra.HORA_EXTRA
			saida += Violacao(
				codigo,
				"Semana de ${inicio.curta()}: ${formatarDuracao(s.extraMin)} além de ${formatarDuracao(s.cargaEfetivaMin)} (carga da semana).",
				f.id, inicio,
			)
		}
	}

	/** Contrato de 44 h depois da virada: ajustar o contrato, sem reduzir salário. */
	val contrato = RegraIndividual { f, _, ctx, saida ->
		val regime = ctx.regimeDoPeriodo()
		if (f.cargaSemanalMin > regime.tetoSemanalMin) {
			saida += Violacao(
				CodigoRegra.CONTRATO_ACIMA_DO_TETO,
				"Contrato de ${formatarDuracao(f.cargaSemanalMin)} por semana; o teto agora é ${regime.tetoHoras} h. " +
					"A escala usa ${regime.tetoHoras} h e o salário não pode diminuir.",
				f.id, null,
			)
		}
	}

	/**
	 * Feriado: no comércio depende de convenção coletiva; e, sem outra folga
	 * na mesma semana, o dia é pago em dobro.
	 */
	val feriados = RegraIndividual { f, turnos, ctx, saida ->
		val diasComTurno = turnos.map { it.data }.toSet()
		turnos.noPeriodo(ctx).filter { ctx.ehFeriado(it.data) }.forEach { t ->
			val nome = ctx.feriados.getValue(t.data)
			if (ctx.politica.comercio && !ctx.politica.convencaoPermiteFeriado) {
				saida += Violacao(
					CodigoRegra.FERIADO_SEM_CONVENCAO,
					"${t.data.curta()} ($nome): no comércio, trabalhar em feriado depende da convenção coletiva.",
					f.id, t.data,
				)
			}
			val semana = ctx.periodo.semanaDe(t.data)
			val inicio = ctx.periodo.inicioDaSemana(semana)
			val livres = (0L..6L).count { inicio.plusDays(it) !in diasComTurno }
			if (livres <= ctx.regimeDaSemana(semana).folgasSemanais) {
				saida += Violacao(
					CodigoRegra.FERIADO_EM_DOBRO,
					"${t.data.curta()} ($nome): sem folga extra na semana, as horas saem em dobro.",
					f.id, t.data,
				)
			}
		}
	}

	val TODAS: List<RegraIndividual> = listOf(
		funcao, ausencia, turnoDuplo, intervalo, jornadaDiaria, menorNoturno, descanso,
		diasSeguidos, folgasSemanais, domingos, horaExtra, contrato, feriados,
	)

	private fun List<Alocacao>.noPeriodo(ctx: Contexto) = filter { ctx.periodo.contem(it.data) }
}
