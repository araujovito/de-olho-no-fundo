import { linkPagina } from './devedores.mjs';
import { baseDosCasos, relatorios } from './risco.mjs';

const carteira = linkPagina({ documentoId: relatorios[baseDosCasos], pagina: 11 });
const fontes = {
  clima: 'https://portal.inmet.gov.br/noticias/el-ni%C3%B1o',
  safra: 'https://www.gov.br/agricultura/pt-br/campanhas/el-nino-agro',
  guerra: 'https://thedocs.worldbank.org/en/doc/2ac43f46629cf90c2ea5b8929a343593-0050012026/related/CMO-October-2026-Special-Focus.pdf#page=8',
  insumos: 'https://thedocs.worldbank.org/en/doc/74e8be41ceb20fa0da750cda2f6b9e4e-0050012026/related/CMO-Pink-Sheet-December-2026.pdf',
  diesel: 'https://www.gov.br/anp/pt-br/centrais-de-conteudo/dados-abertos/serie-historica-de-precos-de-combustiveis',
  fertz: 'https://fertz.com.br/',
};

// TODO (docs/matriz-exposicao.md, Lacunas): os valores abaixo foram digitados da Pink Sheet em PDF. /api/fatores já
// serve pink-ureia e pink-dap (e o Brent em pink-brent) com o documento e a licença; trocar pede uma amostra de
// /api/fatores em scripts/amostras, carregar em /risco e refazer risco-cenarios.test.mjs, que hoje confere estes números.
export const mercado = {
  publicacao: '02/12/2026',
  anterior: '10/2026',
  recente: '11/2026',
  fonte: fontes.insumos,
  series: [
    // Especificação e página como na Pink Sheet: o petróleo está na p. 1, os fertilizantes na p. 2.
    { nome: 'Ureia', especificacao: 'Europa Oriental, spot f.o.b. Oriente Médio', unidade: 'US$/t', anterior: 420.0, recente: 414.4, pagina: 2 },
    { nome: 'DAP (fosfato diamônico)', especificacao: 'spot f.o.b. Golfo dos EUA', unidade: 'US$/t', anterior: 803.1, recente: 779.8, pagina: 2 },
    { nome: 'Brent', especificacao: 'petróleo do Reino Unido, 38° API', unidade: 'US$/barril', anterior: 125.0, recente: 95.3, pagina: 1 },
  ],
};

export const variacao = (anterior, atual) =>
  Number.isFinite(anterior) && anterior > 0 && Number.isFinite(atual) ? (atual / anterior - 1) * 100 : null;

// Posições do fundo, não dívida total. Nomes/atividade/UF/valor da carta, não sede ou localização do lastro.
const posicoes = {
  lermen: ['Lermen', 'Algodão e grãos', 'MT', 47.1, 2.9],
  agronorte: ['Agronorte', 'Grãos', 'MT', 39.2, 2.4],
  lar: ['LAR Cooperativa', 'Cooperativa', 'PR / SP / MS', 36.3, 2.2],
  leal: ['Grupo Leal', 'Algodão e grãos', 'BA', 28.2, 1.7],
  fertz: ['Fertz', 'Insumos agrícolas', 'PA', 13.2, 0.8],
  capal: ['Capal', 'Cooperativa', 'PR', 12.9, 0.8],
  copagri: ['Copagri', 'Trading e beneficiamento', 'MT / SP', 12.3, 0.8],
  itaueira: ['Itaueira', 'Melão', 'BA / PI / CE', 8.4, 0.5],
  dacalda: ['Dacalda', 'Açúcar e etanol', 'PR', 8.3, 0.5],
};

export const cenarios = [
  {
    id: 'seca', titulo: 'El Niño · seca e calor',
    tese: 'Déficit hídrico pode afetar plantio, rendimento e irrigação. O efeito depende do município e da fase da safra; tempo seco também pode ajudar a colheita.',
    observacao: 'Conferir município, calendário da cultura, chuva observada e irrigação. UF inteira não equivale à área afetada.',
    fontes: [['INMET · boletim climático', fontes.clima], ['Mapa · impactos por região e safra', fontes.safra]],
    expostos: [
      ['leal', 'Atenção à água no plantio e enchimento de grãos na BA; a fase da lavoura e o município precisam ser confirmados.'],
      ['lermen', 'Partes de MT podem sofrer atraso nas chuvas; conferir onde estão as lavouras e a janela do algodão e dos grãos.'],
      ['agronorte', 'Checar se a produção em MT coincide com áreas de chuva irregular e se a janela da segunda safra mudou.'],
      ['itaueira', 'A disponibilidade de água importa para o melão; confirmar bacias, irrigação e reservatórios antes de inferir perda.'],
    ],
  },
  {
    id: 'chuva', titulo: 'El Niño · excesso de chuva no Sul',
    tese: 'Solo encharcado, colheita atrasada e interrupção de rotas podem pesar sobre produtores, cooperativas e indústrias expostas.',
    observacao: 'Confirmar quais unidades, cooperados ou fornecedores são afetados. A carteira não separa o valor por estado.',
    fontes: [['INMET · boletim climático', fontes.clima], ['Mapa · impactos por região e safra', fontes.safra]],
    expostos: [
      ['lar', 'O PR é uma das três UFs reportadas: verificar concentração dos cooperados e gargalos de recebimento de grãos.'],
      ['capal', 'A carteira aponta PR; conferir onde estão os cooperados e a capacidade de secagem e armazenagem.'],
      ['dacalda', 'Chuva persistente durante a moagem pode limitar a colheita de cana e o acesso a estradas rurais. Não atribui o atraso anterior ao clima.'],
    ],
  },
  {
    id: 'fertilizantes', titulo: 'Insumos · fertilizantes mais caros',
    tese: 'Custos de adubação podem pressionar margem e caixa dos produtores. Fabricantes e revendas podem repassar preços, mas podem precisar de mais capital de giro.',
    observacao: 'Conferir compras já travadas, câmbio, estoque e capacidade de repasse. Preço internacional não é custo contratado no Brasil.',
    fontes: [['Banco Mundial · preços de referência', fontes.insumos + '#page=2'], ['Fertz · atividade declarada pela empresa', fontes.fertz]],
    expostos: [
      ['lermen', 'Algodão e grãos: conferir compras de insumos já contratadas e relação entre preço de venda e custo de adubação.'],
      ['agronorte', 'Grãos: checar o custo efetivo da próxima safra e as trocas de insumos por produção futura.'],
      ['leal', 'Algodão e grãos: custo maior pode pressionar caixa se os insumos ainda não foram contratados. O caso de crédito é acompanhado separadamente.'],
      ['fertz', 'Produção e distribuição de NPK: o efeito pode ser dos dois lados. Checar estoque, custo de reposição e repasse.'],
    ],
  },
  {
    id: 'frete', titulo: 'Guerras · energia, diesel e frete',
    tese: 'O canal monitorado é a interrupção de energia e rotas, como no estreito de Ormuz. Ela pode afetar gás, fertilizantes e transporte; o mesmo choque não deve contar duas vezes.',
    observacao: 'Checar rota efetiva, contratos de frete, repasse e diesel na região. Petróleo internacional não é diesel na bomba.',
    fontes: [['Banco Mundial · transmissão de choques geopolíticos', fontes.guerra], ['ANP · série de diesel no Brasil', fontes.diesel]],
    expostos: [
      ['lar', 'Recebimento e transporte em PR, SP e MS: seguir frete contratado e possibilidade de repasse.'],
      ['fertz', 'Opera em Barcarena (PA). Verificar origem dos insumos e rotas antes de associar um conflito específico à operação.'],
      ['copagri', 'Trading e beneficiamento em MT e SP: checar frete rodoviário, rotas e cláusulas de repasse.'],
    ],
  },
];

export function posicoesDoCenario(cenario) {
  return cenario.expostos.map(([id, nota]) => {
    const [nome, setor, uf, valor, pl] = posicoes[id];
    return { id, nome, setor, uf, valor, pl, fonte: carteira, nota };
  }).sort((a, b) => b.valor - a.valor);
}
