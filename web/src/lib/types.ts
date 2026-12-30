/*
 * Os formatos que a API devolve (espelho dos DTOs em Kotlin).
 * Datas vêm como "2027-01-04"; horários como "07:00"; dinheiro em centavos;
 * duração em minutos.
 */

export type Papel = "DONO" | "GERENTE";

export type Regime = {
  desde: string;
  tetoHoras: number;
  folgasSemanais: number;
  nome: string;
  fonte: string;
  conferido: boolean;
};

export type Empresa = {
  id: number;
  nome: string;
  cidade: string;
  uf: string;
  comercio: boolean;
  acordoCompensacao: boolean;
  convencaoPermiteFeriado: boolean;
  abreEmFeriados: boolean;
  empresaCidada: boolean;
  demo: boolean;
};

export type Usuario = { id: number; nome: string; email: string; papel: Papel; ativo: boolean };

export type Eu = { usuario: Usuario; empresa: Empresa; regimeAtual: Regime; proximoRegime: Regime | null; hoje: string };

export type DemoSaida = { eu: Eu; linkFuncionario: string; funcionario: string };

export type Funcao = { id: number; nome: string; cor: string };

export type Modelo = {
  id: number;
  nome: string;
  inicio: string;
  fim: string;
  intervaloInicio: string | null;
  intervaloMin: number;
  trabalhadoMin: number;
  computadoMin: number;
  noturnoMin: number;
};

export type DiaCobertura = "SEG" | "TER" | "QUA" | "QUI" | "SEX" | "SAB" | "DOM" | "FERIADO";

export type CoberturaItem = { id?: number; funcaoId: number; dia: DiaCobertura; inicio: string; fim: string; quantidade: number };

export type Feriado = { id: number | null; data: string; nome: string; nacional: boolean };

export type TipoAusencia = "FERIAS" | "ATESTADO" | "LICENCA_PATERNIDADE" | "LICENCA_MATERNIDADE" | "OUTRA";

export type Ausencia = {
  id: number;
  tipo: TipoAusencia;
  rotulo: string;
  inicio: string;
  fim: string;
  observacao: string | null;
  estabilidadeAte: string | null;
};

export type Funcionario = {
  id: number;
  nome: string;
  funcoes: number[];
  cargaSemanalMin: number;
  cargaEfetivaMin: number;
  salarioCentavos: number | null;
  valorHoraCentavos: number | null;
  menorDeIdade: boolean;
  aprendiz: boolean;
  folgasPreferidas: number[];
  ativo: boolean;
  temLink: boolean;
  ausencias: Ausencia[];
  alertas: string[];
};

export type StatusEscala = "RASCUNHO" | "PUBLICADA" | "SUBSTITUIDA";

export type EscalaResumo = {
  id: number;
  inicio: string;
  fim: string;
  semanas: number;
  versao: number;
  status: StatusEscala;
  nota: number | null;
  motivo: string | null;
  criadaEm: string;
  criadaPor: string;
  publicadaEm: string | null;
  publicadaPor: string | null;
};

export type Turno = {
  funcionarioId: number;
  data: string;
  funcaoId: number;
  inicio: string;
  fim: string;
  intervaloInicio: string | null;
  intervaloMin: number;
  trabalhadoMin: number;
  noturnoMin: number;
};

export type PessoaNaEscala = {
  id: number;
  nome: string;
  funcoes: number[];
  cargaSemanalMin: number;
  cargaEfetivaMin: number;
  menorDeIdade: boolean;
  aprendiz: boolean;
  folgasPreferidas: number[];
  ausencias: { rotulo: string; inicio: string; fim: string }[];
  minutosPorSemana: number[];
  extrasMin: number;
  domingos: number;
};

export type Gravidade = "BLOQUEIA" | "ALERTA";

export type Violacao = {
  regra: string;
  titulo: string;
  baseLegal: string;
  gravidade: Gravidade;
  mensagem: string;
  funcionarioId: number | null;
  data: string | null;
  funcaoId: number | null;
};

export type Nota = {
  pontos: number;
  coberturaPercentual: number;
  justicaDomingos: number;
  preferenciasAtendidas: number;
  preferenciasTotal: number;
  horasExtrasMin: number;
};

export type EscalaDetalhe = {
  escala: EscalaResumo;
  regime: Regime;
  funcoes: Funcao[];
  modelos: Modelo[];
  pessoas: PessoaNaEscala[];
  dias: { data: string; feriado: string | null; fechado: boolean }[];
  turnos: Turno[];
  violacoes: Violacao[];
  /** Por hora do dia (24): [quantas pessoas há, quantas precisa]. */
  cobertura: { funcaoId: number; data: string; horas: [number, number][] }[];
  diagnosticos: { data: string; funcaoId: number; inicio: string; fim: string; faltam: number; resumo: string }[];
  nota: Nota;
  podePublicar: boolean;
  editavel: boolean;
  versoes: EscalaResumo[];
};

export type AlteracaoSimulada = {
  novas: Violacao[];
  resolvidas: number;
  bloqueiosDepois: number;
  coberturaAntes: number;
  coberturaDepois: number;
};

export type TurnoEntrada = { funcaoId: number; inicio: string; fim: string; intervaloInicio: string | null; intervaloMin: number };

export type Mudanca = { funcionarioId: number; data: string; turno: TurnoEntrada | null };

export type Custos = {
  pessoas: {
    funcionarioId: number;
    nome: string;
    salarioCentavos: number;
    divisor: number;
    valorHoraCentavos: number;
    extraMin: number;
    extraCentavos: number;
    noturnoMin: number;
    noturnoCentavos: number;
    feriadoMin: number;
    feriadoCentavos: number;
  }[];
  folhaMensalCentavos: number;
  adicionaisMensaisCentavos: number;
  totalMensalCentavos: number;
  custoPorHoraCentavos: number;
  aviso: string;
};

export type Sugestao = {
  funcaoId: number;
  funcao: string;
  cargaSemanalMin: number;
  buracoMin: number;
  cobertoMin: number;
  percentual: number;
  salarioEstimadoCentavos: number;
  turnos: Turno[];
};

export type Cenario = {
  regime: Regime;
  capacidadeSemanalMin: number;
  necessidadeSemanalMin: number;
  coberturaPercentual: number;
  buracoSemanalMin: number;
  horasExtrasMin: number;
  folhaMensalCentavos: number;
  adicionaisMensaisCentavos: number;
  contratacaoMensalCentavos: number;
  totalMensalCentavos: number;
  valorHoraMedioCentavos: number;
  sugestoes: Sugestao[];
  bloqueios: number;
};

export type Simulacao = { inicio: string; semanas: number; cenarios: Cenario[]; aviso: string };

export type StatusTroca = "PENDENTE_COLEGA" | "PENDENTE_GERENTE" | "APROVADA" | "RECUSADA" | "CANCELADA";

export type Troca = {
  id: number;
  solicitante: { id: number; nome: string };
  colega: { id: number; nome: string };
  datas: string[];
  mensagem: string | null;
  status: StatusTroca;
  statusRotulo: string;
  criadaEm: string;
  decididaPor: string | null;
  motivoRecusa: string | null;
  escalaNovaId: number | null;
  antes: Turno[];
  depois: Turno[];
};

export type AnaliseTroca = { possivel: boolean; problemas: string[]; antes: Turno[]; depois: Turno[] };

export type Portal = {
  id: number;
  nome: string;
  empresa: string;
  funcoes: string[];
  hoje: string;
  versaoPublicada: string | null;
  dias: { data: string; feriado: string | null; turno: Turno | null; funcao: string | null; colegas: { id: number; nome: string; inicio: string; fim: string }[] }[];
  proximaFolga: string | null;
  domingosLivres: number;
  minutosNaSemana: number;
  cargaSemanalMin: number;
  colegas: { id: number; nome: string; funcoes: string[] }[];
  trocas: Troca[];
};

export type NivelAviso = "URGENTE" | "ATENCAO" | "INFO";

export type Painel = {
  hoje: string;
  regimeAtual: Regime;
  transicao: { proximo: Regime; dias: number; contratosAcima: ContratoAcima[] } | null;
  contratosAcimaHoje: ContratoAcima[];
  equipeAtiva: number;
  semLink: number;
  escalaAtual: EscalaResumo | null;
  proxima: EscalaResumo | null;
  rascunhos: EscalaResumo[];
  trocasParaDecidir: number;
  ausentesHoje: string[];
  avisos: { nivel: NivelAviso; titulo: string; detalhe: string; acao: string | null }[];
  configurado: { funcoes: boolean; turnos: boolean; cobertura: boolean; equipe: boolean; escala: boolean };
};

export type ContratoAcima = { funcionarioId: number; nome: string; cargaSemanalMin: number; tetoMin: number };
