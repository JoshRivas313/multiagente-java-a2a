"""Prueba de contrato del auditor alternativo contra los JSON de contracts/audit/v1 (los mismos que prueban Argos y Core)."""
import json
import os
import unittest

import auditor_alternativo as alt

DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "contracts", "audit", "v1")


def load(name):
    return json.load(open(os.path.join(DIR, name), encoding="utf-8"))


def paths(node, prefix=""):
    out = set()
    if isinstance(node, dict):
        for k, v in node.items():
            out.add(f"{prefix}.{k}")
            out |= paths(v, f"{prefix}.{k}")
    elif isinstance(node, list):
        for el in node:
            out |= paths(el, prefix + "[]")
    return out


class ContratoAuditV1(unittest.TestCase):
    def test_todo_lo_que_emite_figura_en_el_ejemplo_de_respuesta(self):
        produced = alt.audit(load("audit-request.example.json"))
        self.assertTrue(paths(produced) <= paths(load("audit-response.example.json")))

    def test_aplica_su_politica_y_pide_corroboracion_para_riesgo_alto(self):
        out = alt.audit(load("audit-request.example.json"))
        self.assertEqual(out["verdict"], "NEEDS_MORE_EVIDENCE")
        self.assertEqual(out["verificationRequests"][0]["requestedSources"], ["ADVISORY_FEED"])
        self.assertIn("auditor-alternativo", out["auditor"])

    def test_su_politica_es_mas_permisiva_que_la_de_argos_con_riesgo_medio(self):
        req = load("audit-request.example.json")
        req["findings"][0]["risk"] = "MEDIUM"
        out = alt.audit(req)
        self.assertEqual(out["verdict"], "ACCEPTED")          # Argos pediria corroboracion tambien para riesgo medio
        self.assertEqual(out["verificationRequests"], [])

    def test_respeta_el_limite_de_rondas(self):
        req = load("audit-request.example.json")
        req["round"] = req["maxRounds"]
        self.assertEqual(alt.audit(req)["verdict"], "INCONCLUSIVE")

    def test_la_agent_card_declara_la_skill_del_contrato(self):
        card = alt.agent_card(8083)
        self.assertEqual(card["skills"][0]["id"], "audit-findings")
        self.assertEqual(card["protocolVersion"], "0.3.0")
        self.assertTrue(card["capabilities"]["streaming"])


if __name__ == "__main__":
    unittest.main()
