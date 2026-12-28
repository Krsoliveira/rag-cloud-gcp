import json
import unittest
from resumir_erros_api import resumir


class ResumoTest(unittest.TestCase):
    def test_omite_entradas_e_mensagens(self):
        evento = {"logger_name": "x.GlobalExceptionHandler",
                  "message": "Erro uri=/api/v1/documentos/id correlationId=privado",
                  "stack_trace": "java.lang.RuntimeException: dado\nCaused by: java.sql.SQLException: segredo"}
        resultado = resumir([json.dumps(evento), "linha inválida"])
        self.assertEqual(resultado[("/api/v1/documentos", "java.sql.SQLException")], 1)
        self.assertNotIn("segredo", str(resultado))


if __name__ == "__main__":
    unittest.main()
