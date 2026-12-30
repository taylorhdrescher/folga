# Folga · escala 5x2 dentro da CLT, sem planilha

Ferramenta para o pequeno comércio (padaria, mercado, farmácia, restaurante, loja) montar a **escala
de trabalho** depois do fim da 6x1. O Folga gera a escala de semanas inteiras em segundos, **confere
19 regras da CLT antes de publicar**, mostra quanto custa cada caminho até a jornada de 40 h e dá a
cada funcionário um link pessoal para ver a própria escala e pedir troca pelo celular.

Feito em **Kotlin 2.4 + Spring Boot 4** (API) e **Next.js 16 + React 19** (site).

![Página inicial](docs/telas/01-inicio.jpg)

## A dor que ele resolve

- A **Emenda Constitucional 141/2026** (promulgada em 16/10/2026) acabou com a escala 6x1: até 8 h por
  dia e 40 h por semana, **dois dias de repouso**, sem reduzir salário
  ([texto oficial](https://planalto.gov.br/ccivil_03/constituicao/emendas/emc/emc141.htm),
  [Fenacon](https://fenacon.org.br/noticias/congresso-promulga-emenda-que-extingue-a-escala-6x1-e-reduz-jornada-para-40-horas-semanais/)).
- A transição tem **duas etapas**: 42 h desde dezembro de 2026 e 40 h em dezembro de 2027. Quem já
  refez a escala uma vez vai ter de refazer de novo daqui a um ano
  ([Portal da Indústria](https://conexaotrabalho.portaldaindustria.com.br/noticias/detalhe/trabalhista/-geral/emenda-constitucional-n-1412026/)).
- A hora fica mais cara: o divisor do salário-hora cai de 220 para 210 e depois 200
  ([Jornal Contábil](https://jornalcontabil.com.br/noticia/hora-extra-vai-ficar-mais-cara-com-a-escala-5x2-veja-como-sera-o-calculo/)).
- O pequeno negócio não tem RH nem sistema de ponto caro. A pergunta dele é prática: **"quem fica em
  cada horário, e quanto custa cobrir o buraco?"**
  ([Sebrae PR](https://sebraepr.com.br/impulsiona/o-fim-da-escala-6x1-nas-mpes-regras-de-transicao-tratamento-especial-e-adaptacao-operacional/)).
  Os sistemas que já existem apontam infrações depois do fato; não montam a escala nem comparam os custos.

O Folga transforma a lei em regras que o computador confere, monta a escala sozinho e deixa o dono
ver o efeito da jornada de 40 h **antes** de ela chegar.

## Como funciona

| Painel | A escala | Editar com conferência |
| --- | --- | --- |
| ![Painel](docs/telas/02-painel.jpg) | ![Grade da escala](docs/telas/03-escala.jpg) | ![Editor de turno](docs/telas/04-editor.jpg) |

1. **Cadastro da operação.** Funções (Balcão, Caixa, Produção), turnos (com intervalo) e a
   **cobertura mínima**: uma grade de dias × horas que se "pinta" com o mouse ou o dedo, dizendo
   quantas pessoas de cada função precisam estar lá.
2. **Equipe.** Carga do contrato, funções que cada um sabe fazer, menor de idade, jovem aprendiz,
   dias que prefere folgar, férias, atestados e licenças.
3. **Gerar.** O Folga monta de 1 a 6 semanas: primeiro uma escala gulosa que respeita todas as regras,
   depois milhares de pequenas mudanças (recozimento simulado) que melhoram a cobertura, dividem os
   domingos de forma justa e atendem as preferências. Dá uma nota de 0 a 100.
4. **Ajustar.** Arrasta um turno para outro dia (ou para cima de outro turno, para trocar). **Enquanto
   arrasta**, a API confere a mudança: a célula fica verde se pode e vermelha se quebraria uma regra,
   com o motivo e a base legal. Também dá para clicar e escolher o turno.
5. **Publicar.** Só publica se nenhuma regra que **bloqueia** estiver quebrada. A versão publicada não
   muda mais: ajustes viram uma nova versão, e a anterior fica no histórico.
6. **Trocas.** O funcionário pede pelo link pessoal, o colega aceita e a gerência aprova. O Folga
   confere a troca antes do pedido e de novo na aprovação, e publica uma nova versão sozinho.

| Cobertura | Trocas | Link do funcionário |
| --- | --- | --- |
| ![Cobertura mínima](docs/telas/05-cobertura.jpg) | ![Trocas](docs/telas/06-trocas.jpg) | ![Link do funcionário no celular](docs/telas/07-celular.jpg) |

### Quanto custa a jornada de 40 h

O simulador gera a escala de verdade três vezes, com a mesma equipe e a mesma necessidade de gente,
uma para cada teto (44, 42 e 40 h), e compara buracos, horas extras, valor-hora e custo de contratar
quem falta. O salário não pode cair; o que sobra vira hora extra ou contratação.

![Simulador 44 × 42 × 40 h](docs/telas/08-simulador.jpg)

### As 19 regras

| Bloqueia a publicação (13) | Base legal |
| --- | --- |
| Pessoa numa função que não exerce | Cadastro da equipe |
| Turno em dia de férias, atestado ou licença | Ausências registradas |
| Mais de um turno no mesmo dia | Regra do Folga |
| Intervalo para refeição ausente ou curto | CLT, art. 71 |
| Mais de 10 h no dia (8 h + 2 h extras) | CLT, art. 59 |
| Aprendiz com mais de 6 h no dia | CLT, art. 432 |
| Menor de 18 anos entre 22h e 5h | CLT, art. 404 |
| Menor de 18 anos com hora extra | CLT, art. 413 |
| Menos de 11 h entre um turno e outro | CLT, art. 66 |
| Descanso semanal curto (24 h por folga + 11 h) | CLT, arts. 66 e 67; Súmula 110 do TST |
| Mais de 6 dias seguidos de trabalho | Lei 605/1949, art. 1º; OJ 410 da SDI-1 do TST |
| Folgas da semana abaixo do mínimo do regime | Constituição, art. 7º, XV (EC 141/2026) |
| Comércio: três domingos seguidos sem folga | Lei 10.101/2000, art. 6º, parágrafo único |

| Avisa, mas deixa publicar (6) | Base legal |
| --- | --- |
| Nenhuma folga no domingo no período | Constituição, art. 7º, XV ("preferencialmente aos domingos") |
| Hora extra planejada | CLT, art. 59 (adicional de 50%) |
| Contrato acima do teto semanal | EC 141/2026, art. 2º: sem redução de salário |
| Feriado no comércio sem convenção coletiva | Lei 10.101/2000, art. 6º-A; Portaria MTE 3.665/2023 |
| Feriado trabalhado sem folga compensatória | Lei 605/1949, art. 9º; Súmula 146 do TST |
| Horário descoberto | Cobertura mínima definida pela empresa |

Com **acordo de compensação** (Ajustes), até 10 h num dia contam como jornada normal compensada em
outro dia; sem ele, o que passar de 8 h no dia entra como hora extra.

### Dois papéis e um link

- **Dono:** tudo, inclusive salários, custos, simulador e quem acessa.
- **Gerente:** monta, ajusta e publica escalas, cadastra a equipe e decide trocas, **sem ver salários
  nem custos** (a API nem manda esses campos para ele).
- **Funcionário:** não tem login. Recebe um link pessoal (pelo WhatsApp, por exemplo) com a própria
  escala, os colegas de turno, a próxima folga, pedidos de troca e um botão para pôr os turnos na
  agenda do celular (arquivo `.ics`).

## Rodar no seu computador

Precisa de **Java 25** e **Node 24**. Sem banco para instalar: em desenvolvimento a API usa H2 num
arquivo local.

```bash
# 1. API (porta 8091)
cd api
./mvnw spring-boot:run          # no Windows: .\mvnw.cmd spring-boot:run

# 2. Site (porta 3101), em outro terminal
cd web
npm ci
npm run dev
```

Abra http://localhost:3101 e clique em **Ver a padaria de exemplo**: o sistema cria uma padaria
fictícia com 14 pessoas, férias, licença-paternidade, um jovem aprendiz, 4 semanas de escala publicada
e duas trocas em andamento. Você entra como dona; a barra do topo abre o "celular" de um funcionário.
Cada demonstração é apagada sozinha depois de 48 h.

A documentação interativa da API fica em http://localhost:8091/swagger-ui.html.

## Arquitetura

```
folga/
├── api/   Kotlin 2.4 · Spring Boot 4 · JdbcClient · Flyway · Spring Security
│   └── io.github.taylorhdrescher.folga
│       ├── regras     o domínio puro: tempo, jornada, as 19 regras, gerador, custos, trocas
│       ├── comum      segurança, erros, limite de requisições, configuração
│       ├── empresa    empresa, usuários, login, papéis
│       ├── operacao   funções, turnos, cobertura, feriados
│       ├── equipe     funcionários, ausências, link pessoal
│       ├── escala     gerar, editar, simular, publicar, versões, custos
│       ├── trocas     pedidos de troca entre colegas
│       ├── portal     o link público do funcionário (e a agenda .ics)
│       ├── painel     o resumo da tela inicial
│       └── demo       a padaria de demonstração
└── web/   Next.js 16 · React 19 · Tailwind 4 · Motion
```

É um **monólito modular**: um programa só, com cada pacote cuidando de um assunto. O pacote `regras`
não conhece Spring nem banco: recebe dados e devolve resultados. Por isso as regras da CLT são testadas
sem subir nada, em milissegundos, e a mesma função que confere a escala gerada confere a editada à mão,
a troca pedida pelo celular e o cenário do simulador.

### Destaques técnicos

- **Gerador em duas fases.** Construção gulosa (cada turno escolhido entre os que não quebram regra,
  priorizando o horário mais descoberto) seguida de **recozimento simulado** com semente fixa: a
  mesma entrada gera a mesma escala. Tem limite de tempo e de iterações configuráveis.
- **Uma linha do tempo da lei.** `TabelaJornada` diz qual teto vale em cada data (44 → 42 → 40 h).
  Escala que atravessa a mudança usa o teto de cada semana. Quando o governo confirmar uma data, muda
  uma linha.
- **Simular antes de salvar.** Toda edição pode ir com `simular: true`: a API devolve só as regras
  **novas** que quebrariam, as que seriam resolvidas e a cobertura antes e depois. É isso que deixa a
  célula verde ou vermelha durante o arrasto.
- **Versões imutáveis.** Publicar congela a escala; ajustar cria a versão seguinte e a anterior vira
  "substituída". Uma troca aprovada publica uma nova versão com o motivo ("Troca entre X e Y").
- **Multi-empresa (multi-tenant).** O SQL é escrito à mão e toda consulta filtra pela empresa de quem
  está logado. Escala de outra empresa responde 404, não 403, para não revelar que ela existe.
- **Relógio injetado.** Prazos (licença-paternidade e estabilidade, "a escala já começou", demo que
  expira) usam um `Clock` do Spring; nos testes ele é fixo em janeiro de 2027.

### Segurança

- Sessão em cookie `HttpOnly` + proteção **CSRF** (token em cookie lido pelo site e devolvido no cabeçalho).
- Senhas com **BCrypt**; a sessão troca de id no login.
- Autorização por papel em **duas camadas** (rota e método, `@PreAuthorize`), e o gerente nem recebe
  os campos de salário.
- O link do funcionário tem 256 bits aleatórios e o banco guarda só o **hash SHA-256**: quem vê o banco
  não consegue abrir a escala de ninguém. Gerar outro link desliga o anterior; desligar a pessoa
  também.
- **Limite de requisições** por IP em login, cadastro, demonstração, geração e link público.
- Cabeçalhos de segurança no site; o link do funcionário não vaza no `Referer` e não é indexado.

## Testes

```bash
cd api && ./mvnw verify      # 76 testes
cd web && npm run lint && npm run typecheck && npm run build
```

- **Regras (unitários, sem Spring):** cada uma das 19 regras com casos que passam e que quebram,
  hora noturna reduzida, divisores, licença-paternidade, custos, trocas, e um **teste de propriedade**:
  para várias equipes e coberturas sorteadas, a escala gerada nunca tem regra que bloqueia.
- **Integração (Spring + banco + HTTP com MockMvc):** o ciclo inteiro (gerar, simular, publicar
  recusado, corrigir, publicar, versão nova), entradas inválidas, menor no turno da noite, licença,
  custos e simulador, segurança (CSRF, papéis, isolamento entre empresas, limite de login, link
  revogado) e a demonstração com as trocas de ponta a ponta.

O CI (GitHub Actions) roda os testes da API num **PostgreSQL de verdade** e o lint, os tipos e o build do site.

## Números

- API: ~5.000 linhas de Kotlin + ~1.300 de testes
- Site: ~6.600 linhas de TypeScript/React
- 13 telas, incluindo o link público do funcionário

## Limites e avisos

- **Não é consultoria jurídica.** As regras seguem a CLT e a EC 141/2026, mas convenções coletivas
  podem mudar limites (domingos, feriados, compensação). Confira com seu contador ou sindicato.
- **A data da primeira etapa.** As reportagens trazem 15, 16 ou 17/12/2026 para o teto de 42 h. O
  Folga usa **16/12/2026** e mostra o regime na tela; é uma linha em `TabelaJornada` para corrigir.
- Os custos são estimativas (salário, hora extra de 50%, adicional noturno de 20% e feriado em dobro).
  Encargos, benefícios e o banco de horas da empresa ficam de fora.
- Todos os dados da demonstração são fictícios.

## Fontes

- [EC 141/2026, texto oficial (Planalto)](https://planalto.gov.br/ccivil_03/constituicao/emendas/emc/emc141.htm)
- [Fenacon: Congresso promulga o fim da 6x1](https://fenacon.org.br/noticias/congresso-promulga-emenda-que-extingue-a-escala-6x1-e-reduz-jornada-para-40-horas-semanais/)
- [Portal da Indústria: o que muda com a EC 141/2026](https://conexaotrabalho.portaldaindustria.com.br/noticias/detalhe/trabalhista/-geral/emenda-constitucional-n-1412026/)
- [Jornal Contábil: hora extra mais cara (novo divisor)](https://jornalcontabil.com.br/noticia/hora-extra-vai-ficar-mais-cara-com-a-escala-5x2-veja-como-sera-o-calculo/)
- [Sebrae PR: o fim da 6x1 nas pequenas empresas](https://sebraepr.com.br/impulsiona/o-fim-da-escala-6x1-nas-mpes-regras-de-transicao-tratamento-especial-e-adaptacao-operacional/)
- [CLT (Decreto-Lei 5.452/1943)](https://www.planalto.gov.br/ccivil_03/decreto-lei/del5452.htm), arts. 58-A, 59, 66, 67, 71, 73, 404, 413 e 432
- [Lei 10.101/2000](https://www.planalto.gov.br/ccivil_03/leis/l10101.htm), arts. 6º e 6º-A (domingos e feriados no comércio)
- [Lei 605/1949](https://www.planalto.gov.br/ccivil_03/leis/l0605.htm) (repouso semanal e feriados)
- Portaria MTE 3.665/2023 (trabalho em feriados no comércio)
- [Fenacon: licença-paternidade de 10 dias em 2027 (Lei 15.371/2026)](https://fenacon.org.br/noticias/licenca-paternidade-sera-ampliada-para-10-dias-a-partir-de-janeiro-de-2027/)
- [Mattos Filho: ampliação da licença-paternidade](https://www.mattosfilho.com.br/unico/ampliacao-licenca-paternidade-2027/)
- Súmulas 110 e 146 e OJ 410 da SDI-1 do TST

## Licença

MIT
