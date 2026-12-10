import itr from './itr.json' with { type: 'json' };
import { fonteItausa } from './dados.mjs';

const cvm = ponto => ({
  nome: `CVM · ITR ${ponto.dataBaseDocumento.slice(0, 4)}`,
  local: `doc. ${ponto.documento}, v${ponto.versao} · conta ${ponto.conta}`,
  href: ponto.href,
});

const dataBR = iso => iso?.split('-').reverse().join('/');
const fonte25 = {
  nome: 'Itaúsa · Relatório da Administração 3T25', local: 'p. 3',
  href: 'https://api.mziq.com/mzfilemanager/v2/d/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/8852c65d-abf2-87f8-2e4e-ad7609a7323f?origin=2#page=3',
};
const fonteBanco = {
  nome: 'Itaú Unibanco · Análise Gerencial 3T26', local: 'p. 5',
  href: 'https://filemanager-cdn.mziq.com/published/42787847-4cf6-4461-94a5-40ed237dca33/204f63e4-ab81-4618-9707-de0a1be27314#page=5',
};
const fonteAegea = {
  nome: 'Itaúsa · Explicação da reapresentação da Aegea', local: 'p. 16',
  href: fonteItausa(16).href,
};

function pontoCvm(ponto, ano, comparativo = false) {
  const janela = ponto.inicio.slice(5) === '01-01' ? '9M' : '3T';
  return {
    rotulo: `${janela}${ano}${comparativo ? ' no ITR 3T26' : ' publicado'}`,
    valor: ponto.valor, data: dataBR(ponto.recebidoEm), fonte: cvm(ponto),
  };
}

function linhaCvm(id, metrica, rotulo) {
  const { publicado25, comparativo25, publicado26 } = itr.empresas[id][metrica];
  const base = (id === 'nts' ? 'ITR individual' : 'ITR consolidado') + ' · R$ milhões';
  return {
    rotulo, base,
    pontos: [pontoCvm(publicado25, '25'), pontoCvm(comparativo25, '25', true), pontoCvm(publicado26, '26')],
    nota: id === 'aegea' ? 'O comparativo no ITR de 2026 incorpora a reapresentação de 2025.'
      : id === 'motiva' ? 'Nestes campos, a diferença entre as duas versões de 2025 é compatível com arredondamento a milhões.'
      : undefined,
    fonteNota: id === 'aegea' ? fonteAegea : undefined,
  };
}

function linhaGerencial(rotulo, base, anterior, atual, fonte) {
  return {
    rotulo, base,
    pontos: [
      { rotulo: '3T25 no relatório 3T26', valor: anterior, fonte },
      { rotulo: '3T26 publicado', valor: atual, fonte },
    ],
  };
}

export function historicoDaEmpresa(id) {
  if (id === 'itausa') return [
    linhaCvm('itausa', 'resultado', 'Lucro contábil atribuível'),
    {
      rotulo: 'Lucro recorrente divulgado', base: 'Gerencial da holding · R$ milhões',
      pontos: [
        { rotulo: '3T25 divulgado na época', valor: 4120, data: '10/11/2025', fonte: fonte25 },
        { rotulo: '3T25 ajustado no gerencial', valor: 4057, data: '09/11/2026', fonte: fonteItausa(4) },
        { rotulo: '3T26 divulgado', valor: 5062, data: '09/11/2026', fonte: fonteItausa(7) },
      ],
      nota: 'O lucro após ajustes no gerencial do 3T25 foi de R$ 4.145 mi; o comparativo no ITR manteve R$ 4.207 mi. São documentos e bases diferentes.',
      fonteNota: fonteItausa(4),
    },
  ];
  if (id === 'itau-unibanco') return [
    linhaGerencial('Resultado recorrente gerencial', 'BRGAAP · relatório próprio · R$ milhões',
      11876, 12617, fonteBanco),
  ];
  if (id === 'copa-energia') return [
    linhaGerencial('EBITDA recorrente', 'Gerencial não auditado, divulgado pela Itaúsa · R$ milhões', 329, 356, fonteItausa(16)),
    linhaGerencial('Capex', 'Gerencial não auditado, divulgado pela Itaúsa · R$ milhões', 119, 202, fonteItausa(16)),
  ];
  if (!Object.hasOwn(itr.empresas, id)) return [];
  return [
    linhaCvm(id, 'resultado', id === 'nts' ? 'Lucro da companhia' : 'Resultado atribuível aos controladores'),
    linhaCvm(id, 'caixaOperacional', 'Caixa operacional acumulado em nove meses'),
  ];
}

const sobre = { nome: 'Itaúsa · Linha do tempo institucional', href: 'https://www.itausa.com.br/sobre-nos/' };
const fre = (pagina) => ({ nome: 'Itaúsa · Formulário de Referência 2023', local: `p. ${pagina} do PDF`,
  href: 'https://api.mziq.com/mzfilemanager/v2/d/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/c143809c-7114-4e11-a402-89ce3ddb7d21?origin=2#page=' + pagina });
const panorama = { nome: 'Itaúsa · Panorama 2024',
  href: 'https://www.itausa.com.br/conteudo/panorama-itausa-2024-solidez-que-impulsiona-o-futuro/' };
const relDiretores = { nome: 'Itaúsa · Comentários dos Diretores', local: 'p. 19 do PDF',
  href: 'https://api.mziq.com/mzfilemanager/v2/d/afd9200b-9b01-4d1c-bdd9-9b2c1e9b3b4d/dca0f50f-0ac3-4bae-8ee7-e418ad087f25?origin=1#page=19' };
export const MARCOS = [
  {
    data: '1974–75', titulo: 'A diversificação vem da origem',
    texto: 'Banco Itaú e Duratex já integravam a estrutura que deu origem à holding. O grupo também atuou em indústria química e tecnologia, com Elekeiroz e Itautec. Este recorte não lista todas as sociedades históricas.',
    fontes: [fre(6), sobre],
  },
  {
    data: '2017–22', titulo: 'Um novo ciclo, não a primeira diversificação',
    texto: 'Cerca de R$ 11 bi em cinco frentes: NTS e Alpargatas (2017), Copagaz (2020), Aegea (2021) e CCR (2022). A integração de Copagaz e Liquigás formou a Copa Energia.',
    fontes: [panorama, sobre],
  },
  {
    data: '2021–22', titulo: 'A XP entrou pela reorganização; a CCR foi comprada',
    texto: 'A XP veio da reorganização do Itaú Unibanco, não de compra pela holding. Em 2022, a Itaúsa comprou 10,33% da CCR, hoje Motiva, por R$ 2,9 bi, usando caixa e a 5ª emissão de debêntures não conversíveis. A emissão de R$ 3,5 bi também reforçou o caixa.',
    fontes: [
      { nome: 'Itaúsa · Reorganização e recebimento de XP', href: 'https://www.itausa.com.br/conteudo/relembre-os-principais-fatos-do-nosso-ano/' },
      { nome: 'Itaúsa · Fechamento do negócio CCR', href: 'https://www.itausa.com.br/conteudo/itausa-conclui-investimento-na-ccr-e-indica-dois-nomes-para-o-conselho-de-adminis/' },
      fre(58),
    ],
  },
  {
    data: '2022–23', titulo: 'Vendas da XP quitaram a 5ª emissão',
    texto: 'Principal pago: R$ 1 bi em dezembro de 2022, R$ 1,5 bi em setembro de 2023 e R$ 1 bi em dezembro de 2023. A Itaúsa manteve a participação na CCR. Foi quitação em caixa, não troca de ações nem conversão de dívida.',
    fontes: [fre(82), relDiretores,
      { nome: 'Itaúsa · Amortização de setembro de 2023', href: 'https://www.itausa.com.br/conteudo/itausa-adianta-pagamento-de-r-16-bilhao-de-debentures/' }],
  },
  {
    data: '2026', titulo: 'A gestão prioriza as empresas que já estão na carteira',
    texto: 'A administração afirma que o foco passou da expansão para a execução das teses, com atuação em conselhos e comitês. Isso não é um compromisso de parar de investir.',
    fontes: [{ nome: 'Itaúsa · Panorama 2026', href: 'https://www.itausa.com.br/newsletter/newsletter-outubro-2026/' }],
  },
];
