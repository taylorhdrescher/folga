package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

/**
 * BLOQUEIA: contra a lei; a escala não pode ser publicada assim e o gerador
 * nunca entrega uma escala com isso.
 * ALERTA: permitido, mas custa dinheiro (hora extra, feriado em dobro) ou
 * deixa a operação descoberta. A escala pode ser publicada.
 */
enum class Gravidade { BLOQUEIA, ALERTA }

/** Cada regra com o seu nome e a base legal, que aparecem na tela. */
enum class CodigoRegra(val titulo: String, val baseLegal: String, val gravidade: Gravidade) {
	FUNCAO("Função que a pessoa não exerce", "Cadastro da equipe", Gravidade.BLOQUEIA),
	AUSENCIA("Pessoa ausente no dia", "Férias, licença ou atestado registrados", Gravidade.BLOQUEIA),
	TURNO_DUPLO("Mais de um turno no mesmo dia", "Regra da Folga: um turno por dia", Gravidade.BLOQUEIA),
	INTERVALO("Intervalo para refeição e descanso", "CLT, art. 71", Gravidade.BLOQUEIA),
	JORNADA_DIARIA("Mais de 10 horas no dia", "CLT, art. 59 (até 2 h extras por dia)", Gravidade.BLOQUEIA),
	APRENDIZ_JORNADA("Aprendiz com mais de 6 horas no dia", "CLT, art. 432", Gravidade.BLOQUEIA),
	MENOR_NOTURNO("Menor de 18 anos entre 22h e 5h", "CLT, art. 404", Gravidade.BLOQUEIA),
	MENOR_HORA_EXTRA("Menor de 18 anos com hora extra", "CLT, art. 413", Gravidade.BLOQUEIA),
	INTERJORNADA("Menos de 11 horas entre um turno e outro", "CLT, art. 66", Gravidade.BLOQUEIA),
	DESCANSO_SEMANAL("Descanso semanal curto (24 h por folga + 11 h)", "CLT, arts. 66 e 67; Súmula 110 do TST", Gravidade.BLOQUEIA),
	DIAS_SEGUIDOS("Mais de 6 dias seguidos de trabalho", "Lei 605/1949, art. 1º; OJ 410 da SDI-1 do TST", Gravidade.BLOQUEIA),
	FOLGAS_SEMANAIS("Folgas da semana abaixo do mínimo", "Constituição, art. 7º, XV (EC 141/2026)", Gravidade.BLOQUEIA),
	DOMINGO_COMERCIO("Três domingos seguidos sem folga", "Lei 10.101/2000, art. 6º, parágrafo único", Gravidade.BLOQUEIA),
	DOMINGO_PREFERENCIAL("Nenhuma folga no domingo no período", "Constituição, art. 7º, XV (preferencialmente aos domingos)", Gravidade.ALERTA),
	HORA_EXTRA("Hora extra planejada", "CLT, art. 59 (adicional de 50%)", Gravidade.ALERTA),
	CONTRATO_ACIMA_DO_TETO("Contrato acima do teto semanal", "EC 141/2026, art. 2º: sem redução de salário", Gravidade.ALERTA),
	FERIADO_SEM_CONVENCAO("Feriado no comércio sem convenção coletiva", "Lei 10.101/2000, art. 6º-A; Portaria MTE 3.665/2023", Gravidade.ALERTA),
	FERIADO_EM_DOBRO("Feriado trabalhado sem folga compensatória", "Lei 605/1949, art. 9º; Súmula 146 do TST", Gravidade.ALERTA),
	COBERTURA("Horário descoberto", "Cobertura mínima definida pela empresa", Gravidade.ALERTA),
}

data class Violacao(
	val regra: CodigoRegra,
	val mensagem: String,
	val funcionarioId: Long? = null,
	val data: LocalDate? = null,
	/** Só na cobertura: qual função está descoberta. */
	val funcaoId: Long? = null,
) {
	val gravidade: Gravidade get() = regra.gravidade
	val bloqueia: Boolean get() = gravidade == Gravidade.BLOQUEIA
}

private val PT_BR = Locale.of("pt", "BR")

/** "sáb 09/01" */
fun LocalDate.curta(): String =
	"%s %02d/%02d".format(dayOfWeek.getDisplayName(TextStyle.SHORT, PT_BR).removeSuffix("."), dayOfMonth, monthValue)
