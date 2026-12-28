import unittest

from comparar_ordenacao import comparar, reordenar


class OrdenacaoTest(unittest.TestCase):
    def test_reordena_sem_perder_desempate(self):
        candidatos = [{"id": "a", "texto": "outra coisa"},
                      {"id": "b", "texto": "Receita anual"},
                      {"id": "c", "texto": "Receita anual"}]
        self.assertEqual([x["id"] for x in reordenar("receita anual", candidatos)], ["b", "c", "a"])
        resultado = comparar([{"pergunta": "receita anual", "relevantes": ["b"],
                               "candidatos": candidatos}], 2)
        self.assertEqual(resultado["rrf"]["mrr"], 0.5)
        self.assertEqual(resultado["lexical"]["mrr"], 1)


if __name__ == "__main__":
    unittest.main()
