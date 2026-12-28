import unittest
from benchmark_layout import comparar, pdf


class LayoutTest(unittest.TestCase):
    def test_pdf_deterministico(self):
        paginas = [[["Ano", "Total"], ["2025", "10"]], [["Ano", "Total"]]]
        conteudo = pdf(paginas)
        self.assertTrue(conteudo.startswith(b"%PDF-1.4"))
        self.assertIn(b"/Count 2", conteudo)
        self.assertEqual(conteudo, pdf(paginas))

    def test_compara_e_exige_pares(self):
        casos = [{"id": "a", "paginas": [[["Ano", "Total"], ["2025", "10"]]]}]
        registros = [{"extrator": "a", "caso": "a", "linhas": [["Ano", "Total"]], "latencia_ms": 10},
                     {"extrator": "b", "caso": "a", "linhas": [["Ano", "Total"], ["2025", "10"]], "latencia_ms": 20}]
        resultado = comparar(casos, registros)
        self.assertEqual(resultado["a"]["recall_linhas"], 0.5)
        self.assertEqual(resultado["b"]["recall_linhas"], 1)
        self.assertIsNone(resultado["b"]["custo_estimado_total"])
        with self.assertRaises(ValueError):
            comparar(casos, registros[:1])

    def test_distingue_ausencia_de_tabela_de_precisao_zero(self):
        casos = [{"id": "a", "paginas": [[["Ano", "Total"]]]}]
        registros = [
            {"extrator": "local", "caso": "a", "linhas": [], "latencia_ms": 2,
             "latencias_ms": [1, 3], "rank_pagina": 0, "calculou": False,
             "resposta_correta": False},
            {"extrator": "layout", "caso": "a", "linhas": [["Ano", "Total"]],
             "latencia_ms": 10, "rank_pagina": 2, "calculou": True,
             "resposta_correta": True},
        ]
        resultado = comparar(casos, registros)
        self.assertIsNone(resultado["local"]["precisao_linhas"])
        self.assertEqual(resultado["local"]["recall_linhas"], 0)
        self.assertEqual(resultado["local"]["latencia_p95_ms"], 3)
        self.assertEqual(resultado["layout"]["mrr_pagina_top5"], 0.5)
        self.assertEqual(resultado["layout"]["respostas_corretas"], 1)


if __name__ == "__main__":
    unittest.main()
