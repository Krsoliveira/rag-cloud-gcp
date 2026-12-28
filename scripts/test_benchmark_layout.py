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


if __name__ == "__main__":
    unittest.main()
