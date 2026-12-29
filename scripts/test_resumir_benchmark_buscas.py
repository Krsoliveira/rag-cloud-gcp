import unittest

from resumir_benchmark_buscas import ESTRATEGIAS, resumir


def caso(documentos, tempos):
    return {"relevantes": ["a"], "medidas": {
        e: [{"documentos": documentos, "ms": t} for t in tempos] for e in ESTRATEGIAS
    }}


class TestResumoBuscas(unittest.TestCase):
    def test_metricas_e_percentis(self):
        resultado = resumir([caso(["b", "a"], [1, 3]), caso(["b"], [2, 4])], 5)
        for estrategia in ESTRATEGIAS:
            resumo = resultado["estrategias"][estrategia]
            self.assertEqual(resumo["recall_at_k"], 0.5)
            self.assertEqual(resumo["mrr_at_k"], 0.25)
            self.assertEqual(resumo["p50_ms"], 2.5)
            self.assertEqual(resumo["p95_ms"], 4)

    def test_perguntas_tomam_mesmo_peso(self):
        resumo = resumir([caso(["a"], [1]), caso(["b"], [1, 1, 1])])
        self.assertEqual(resumo["estrategias"]["lexical"]["recall_at_k"], 0.5)

    def test_rejeita_dados_invalidos(self):
        for casos in ([], [caso(["a"], [])], [caso(["a"], [float("nan")])],
                      [caso(["a"], [-1])]):
            with self.assertRaises(ValueError):
                resumir(casos)


if __name__ == "__main__":
    unittest.main()
