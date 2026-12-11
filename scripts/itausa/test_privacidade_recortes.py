"""Confere fixtures versionadas sem imprimir nomes ou documentos em caso de erro."""
import csv
from pathlib import Path
import re
import unittest


REPO = Path(__file__).resolve().parents[2]
RECORTE = REPO / "backend/src/test/resources/itausa/i1-fre"
CAMPOS = (
    ("Tipo_Pessoa_Acionista", "Acionista", "CPF_CNPJ_Acionista"),
    ("Tipo_Pessoa_Acionista_Relacionado", "Acionista_Relacionado", "CPF_CNPJ_Acionista_Relacionado"),
    ("Tipo_Pessoa_Representante_Legal", "Representante_Legal", "CPF_CNPJ_Representante_legal"),
)
CAMPOS_DOCUMENTO = {trio[2] for trio in CAMPOS}
CPF_FORMATADO = re.compile(r"(?<!\d)\d{3}\.\d{3}\.\d{3}-\d{2}(?!\d)")


def digitos_sinteticos(chave):
    digitos = "900000" + chave
    for _ in range(2):
        soma = sum(int(d) * peso for d, peso in zip(digitos, range(len(digitos) + 1, 1, -1)))
        digitos += str((soma * 10 % 11) % 10)
    return digitos


class PrivacidadeRecortes(unittest.TestCase):
    def test_identificadores_das_pessoas_fisicas_sao_sinteticos(self):
        chaves_por_arquivo = {}
        for ano in range(2023, 2027):
            caminho = RECORTE / f"fre_cia_aberta_posicao_acionaria_{ano}.csv"
            chaves = set()
            with caminho.open(encoding="latin-1", newline="") as origem:
                tabela = csv.DictReader(origem, delimiter=";")
                self.assertTrue(all(k in tabela.fieldnames for trio in CAMPOS for k in trio))
                for linha, registro in enumerate(tabela, 2):
                    for tipo, nome, documento in CAMPOS:
                        doc = registro[documento]
                        digitos = re.sub(r"\D", "", doc)
                        if registro[tipo].strip().upper() != "PF" and len(digitos) != 11:
                            self.assertFalse(CPF_FORMATADO.search(registro[nome]) is not None,
                                             f"Identificador pessoal fora da coluna de documento: {ano}:{linha}")
                            continue
                        apelido = re.fullmatch(r"PESSOA FISICA ([0-9]{3})", registro[nome])
                        # Os pseudônimos e os documentos sintéticos foram numerados separadamente.
                        self.assertTrue(apelido is not None and len(digitos) == 11
                                        and digitos == digitos_sinteticos(digitos[6:9]),
                                        f"Registro de pessoa física fora do padrão sintético: {ano}:{linha}")
                        chaves.add(apelido[1])
                    for campo, valor in registro.items():
                        if campo not in CAMPOS_DOCUMENTO:
                            self.assertFalse(CPF_FORMATADO.search(valor) is not None,
                                             f"Identificador pessoal em outra coluna: {ano}:{linha}")
            chaves_por_arquivo[ano] = chaves
        self.assertTrue(all(chaves_por_arquivo.values()), "Os quatro recortes devem preservar casos de agregação")


if __name__ == "__main__":
    unittest.main()
