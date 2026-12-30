package io.github.taylorhdrescher.folga.regras

import java.time.LocalDate

/**
 * Licença-paternidade (Lei 15.371/2026): 5 dias até 2026, 10 dias a partir
 * de 01/01/2027, 15 em 2028 e 20 em 2029 (esta última depende da meta
 * fiscal). Empresa Cidadã (Lei 11.770/2008) soma mais 15 dias. Do início
 * da licença até 1 mês depois do fim, não pode haver dispensa sem justa
 * causa.
 *
 * O ano que vale é o do nascimento ou da adoção (início da licença).
 */
object LicencaPaternidade {

	fun dias(inicio: LocalDate, empresaCidada: Boolean): Int {
		val base = when {
			inicio.year <= 2026 -> 5
			inicio.year == 2027 -> 10
			inicio.year == 2028 -> 15
			else -> 20
		}
		return base + if (empresaCidada) 15 else 0
	}

	fun ausencia(inicio: LocalDate, empresaCidada: Boolean): Ausencia =
		Ausencia(TipoAusencia.LICENCA_PATERNIDADE, inicio, inicio.plusDays(dias(inicio, empresaCidada) - 1L))

	/** Até quando a pessoa não pode ser dispensada sem justa causa. */
	fun estabilidadeAte(licenca: Ausencia): LocalDate = licenca.fim.plusMonths(1)
}
