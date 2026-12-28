import unittest

from avaliar_recuperacao import avaliar


class AvaliacaoTest(unittest.TestCase):
    def test_metricas_e_deduplicacao(self):
        resultado = avaliar([{"relevantes": ["a", "b"], "recuperados": ["x", "a", "a", "b"]}], 2)
        self.assertEqual(resultado["recall"], 0.5)
        self.assertEqual(resultado["mrr"], 0.5)

    def test_rejeita_casos_invalidos(self):
        with self.assertRaises(ValueError):
            avaliar([], 5)
        with self.assertRaises(ValueError):
            avaliar([{"relevantes": [], "recuperados": []}], 5)


if __name__ == "__main__":
    unittest.main()

