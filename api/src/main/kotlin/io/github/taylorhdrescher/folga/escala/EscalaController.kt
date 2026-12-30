package io.github.taylorhdrescher.folga.escala

import io.github.taylorhdrescher.folga.empresa.UsuarioLogado
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.validation.Valid
import org.springframework.http.HttpStatus
import org.springframework.security.access.prepost.PreAuthorize
import org.springframework.security.core.annotation.AuthenticationPrincipal
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
@Tag(name = "Escalas")
class EscalaController(private val servico: EscalaService) {

	@GetMapping("/escalas")
	fun listar(@AuthenticationPrincipal eu: UsuarioLogado) = servico.listar(eu)

	@PostMapping("/escalas")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Gera um rascunho de escala 5x2 respeitando a CLT (pode levar alguns segundos)")
	fun gerar(@AuthenticationPrincipal eu: UsuarioLogado, @Valid @RequestBody d: GerarEntrada) = servico.gerar(eu, d)

	@GetMapping("/escalas/{id}")
	@Operation(summary = "A escala completa: turnos, regras quebradas, cobertura hora a hora e nota")
	fun detalhe(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.detalhe(eu, id)

	@PostMapping("/escalas/{id}/alteracoes")
	@Operation(summary = "Põe ou tira turnos do rascunho. Com simular=true só confere (arrastar e soltar)")
	fun alterar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long, @Valid @RequestBody d: AlteracaoEntrada) =
		servico.alterar(eu, id, d)

	@PostMapping("/escalas/{id}/regerar")
	@Operation(summary = "Gera de novo o rascunho (depois de mudar equipe, cobertura ou ausências)")
	fun regerar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.regerar(eu, id)

	@PostMapping("/escalas/{id}/publicar")
	@Operation(summary = "Publica: a equipe passa a ver. Bloqueado se alguma regra da CLT for quebrada")
	fun publicar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.publicar(eu, id)

	@PostMapping("/escalas/{id}/nova-versao")
	@ResponseStatus(HttpStatus.CREATED)
	@Operation(summary = "Copia a escala publicada para um rascunho novo")
	fun novaVersao(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.novaVersao(eu, id)

	@DeleteMapping("/escalas/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	fun apagar(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.apagar(eu, id)

	@GetMapping("/escalas/{id}/custos")
	@PreAuthorize("hasRole('DONO')")
	@Operation(summary = "Quanto essa escala custa por mês (salários, horas extras, adicional noturno, feriados)")
	fun custos(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.custos(eu, id)

	@GetMapping("/escalas/{id}/sugestoes")
	@Operation(summary = "Se faltam pessoas: que contratação (função e carga) fecha os buracos")
	fun sugestoes(@AuthenticationPrincipal eu: UsuarioLogado, @PathVariable id: Long) = servico.sugestoes(eu, id)

	@PostMapping("/simulacoes/transicao")
	@PreAuthorize("hasRole('DONO')")
	@Operation(summary = "A mesma equipe em 44 h, 42 h e 40 h: cobertura, horas extras e custo de cada cenário")
	fun simular(@AuthenticationPrincipal eu: UsuarioLogado, @RequestBody(required = false) d: SimulacaoEntrada?) =
		servico.simular(eu, d ?: SimulacaoEntrada())
}
