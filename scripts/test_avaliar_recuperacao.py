import unittest

from avaliar_recuperacao import avaliar, comparar_baseline


class AvaliacaoTest(unittest.TestCase):
    def test_metricas_e_deduplicacao(self):
        resultado = avaliar([{"relevantes": ["a", "b"], "recuperados": ["x", "a", "a", "b"]}], 2)
        self.assertEqual(resultado["recall"], 0.5)
        self.assertEqual(resultado["mrr"], 0.5)

    def test_numeros_citacoes_e_regressao(self):
        resultado = avaliar([
            {"relevantes": ["a"], "recuperados": ["a"], "valor_esperado": "50.0",
             "valor_obtido": "50", "citacoes_esperadas": ["a"], "citacoes_obtidas": ["a"]},
            {"relevantes": ["b"], "recuperados": [], "valor_esperado": "2",
             "valor_obtido": "NaN", "citacoes_esperadas": ["b"], "citacoes_obtidas": ["a"]}
        ], 5)
        self.assertEqual(resultado["precisao_numerica"], 0.5)
        self.assertEqual(resultado["citacoes_validas"], 0.5)
        self.assertEqual(comparar_baseline(resultado, {"k": 5, "recall": 1}, 0.1), ["recall"])

    def test_baseline_exige_metricas_e_k_compativeis(self):
        resultado = avaliar([{"relevantes": ["a"], "recuperados": ["a"]}], 5)
        with self.assertRaises(ValueError):
            comparar_baseline(resultado, {"k": 3, "recall": 1}, 0)
        with self.assertRaises(ValueError):
            comparar_baseline(resultado, {"k": 5, "precisao_numerica": 1}, 0)

    def test_rejeita_casos_invalidos(self):
        with self.assertRaises(ValueError):
            avaliar([], 5)
        with self.assertRaises(ValueError):
            avaliar([{"relevantes": [], "recuperados": []}], 5)


if __name__ == "__main__":
    unittest.main()

