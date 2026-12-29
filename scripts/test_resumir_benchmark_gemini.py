import unittest

from resumir_benchmark_gemini import resumir


class TestResumoGemini(unittest.TestCase):
    def test_metricas_e_custo(self):
        base = {"ms": 10, "tokensEntrada": 100, "tokensSaidaERaciocinio": 20,
                "bytesEmbedding": 100, "pergunta": "a", "fontes": []}
        resultado = resumir([
            dict(base, deveriaResponder=True, respondeu=True, fatosPresentes=True, citacaoCorreta=True),
            dict(base, pergunta="b", ms=20, deveriaResponder=False, respondeu=False,
                 fatosPresentes=False, citacaoCorreta=False),
        ])
        self.assertEqual(resultado["fatos_e_citacao"], 1)
        self.assertEqual(resultado["recusas_corretas"], 1)
        self.assertEqual(resultado["p50_ms"], 15)
        self.assertEqual(resultado["p95_ms"], 20)
        self.assertAlmostEqual(resultado["custo_consultas_usd_estimado"], 0.000756)
        self.assertAlmostEqual(resultado["custo_medio_por_consulta_usd_estimado"], 0.000378)

    def test_uso_ausente_nao_vira_custo_zero(self):
        base = {"ms": 1, "tokensEntrada": -1, "tokensSaidaERaciocinio": -1,
                "bytesEmbedding": 1, "pergunta": "a", "fontes": [],
                "respondeu": False, "fatosPresentes": False, "citacaoCorreta": False}
        resultado = resumir([dict(base, deveriaResponder=True), dict(base, deveriaResponder=False)])
        self.assertIsNone(resultado["custo_consultas_usd_estimado"])
